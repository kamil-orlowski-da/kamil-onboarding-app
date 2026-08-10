// Copyright (c) 2026, Digital Asset (Switzerland) GmbH and/or its affiliates. All rights reserved.
// SPDX-License-Identifier: 0BSD

package com.digitalasset.demo.ledger;

import static com.digitalasset.demo.utility.TracingUtils.*;

import com.daml.ledger.api.v2.*;
import com.digitalasset.demo.config.LeasingParties;
import com.digitalasset.demo.config.LedgerConfig;
import com.digitalasset.demo.security.TokenProvider;
import com.digitalasset.transcode.Converter;
import com.digitalasset.transcode.codec.proto.ProtobufCodec;
import com.digitalasset.transcode.java.Choice;
import com.digitalasset.transcode.java.ContractId;
import com.digitalasset.transcode.java.Template;
import com.digitalasset.transcode.java.Utils;
import com.digitalasset.transcode.schema.Dictionary;
import com.digitalasset.transcode.schema.Identifier;
import com.google.common.util.concurrent.FutureCallback;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.MoreExecutors;
import daml.Daml;
import io.grpc.*;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nonnull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Submits commands to Canton, as one of the parties this deployment can act for.
 *
 * <p>One connection per organisation, not one per process. Each party lives on its own participant
 * and can only be acted for through that node with that node's own token, so the acting party
 * decides the channel — there is no connection that could submit as somebody else even by mistake.
 *
 * <p>Every entry point therefore takes the acting party. Pass the authenticated party, which is
 * what {@code AuthUtils.asAuthenticatedParty} hands you; a party this deployment has no connection
 * for is a programming error and fails fast rather than reaching the wrong node.
 */
@Component
public class LedgerApi {
  private final String APP_ID;
  private final Map<String, Connection> connections;
  private final Dictionary<Converter<Object, ValueOuterClass.Value>> dto2Proto;
  private final Dictionary<Converter<ValueOuterClass.Value, Object>> proto2Dto;

  private final Logger logger = LoggerFactory.getLogger(LedgerApi.class);

  /** One participant's stubs. The party is the key, so it is not repeated in here. */
  private record Connection(
      CommandSubmissionServiceGrpc.CommandSubmissionServiceFutureStub submission,
      CommandServiceGrpc.CommandServiceFutureStub commands) {}

  @Autowired
  public LedgerApi(
      LedgerConfig ledgerConfig, Optional<TokenProvider> tokenProvider, LeasingParties parties) {
    APP_ID = ledgerConfig.getApplicationId();

    Map<String, Connection> built = new LinkedHashMap<>();
    for (LeasingParties.Deployment deployment : parties.active()) {
      // Shared-secret mode hands each party its own backend token through the onboarding
      // volume. In oauth2 mode there is no such token and the backend mints one from client
      // credentials instead, which is what TokenProvider does.
      TokenProvider token;
      if (deployment.getToken() != null && !deployment.getToken().isBlank()) {
        String value = deployment.getToken();
        token = () -> value;
      } else {
        token =
            tokenProvider.orElseThrow(
                () ->
                    new IllegalStateException(
                        "No ledger token for "
                            + deployment.getParty()
                            + " and no TokenProvider to mint one"));
      }

      ManagedChannel channel =
          ManagedChannelBuilder.forAddress(ledgerConfig.getHost(), deployment.getLedgerPort())
              .usePlaintext()
              .intercept(new Interceptor(token))
              .build();

      // Single log statement, not duplicating attributes for spans, so leaving as-is:
      logger
          .atInfo()
          .addKeyValue("host", ledgerConfig.getHost())
          .addKeyValue("port", deployment.getLedgerPort())
          .addKeyValue("party", deployment.getParty())
          .addKeyValue("role", deployment.getRole())
          .log("Connected to ledger");

      built.put(
          deployment.getParty(),
          new Connection(
              CommandSubmissionServiceGrpc.newFutureStub(channel),
              CommandServiceGrpc.newFutureStub(channel)));
    }
    connections = Map.copyOf(built);

    ProtobufCodec protoCodec = new ProtobufCodec();
    dto2Proto = Utils.getConverters(Daml.ENTITIES, protoCodec);
    proto2Dto = Utils.getConverters(protoCodec, Daml.ENTITIES);
  }

  private Connection connection(String actingParty) {
    Connection connection = connections.get(actingParty);
    if (connection == null) {
      throw new IllegalArgumentException(
          String.format(
              "No ledger connection for party %s. This deployment can act as %s.",
              actingParty, connections.keySet()));
    }
    return connection;
  }

  @WithSpan
  public <T extends Template> CompletableFuture<Void> create(
      String actingParty, T entity, String commandId) {
    var ctx =
        tracingCtx(
            logger,
            "Creating contract",
            "commandId",
            commandId,
            "templateId",
            entity.templateId().toString(),
            "actingParty",
            actingParty,
            "applicationId",
            APP_ID);
    return traceWithStartEvent(
        ctx,
        () -> {
          CommandsOuterClass.Command.Builder command = CommandsOuterClass.Command.newBuilder();
          ValueOuterClass.Value payload = dto2Proto.template(entity.templateId()).convert(entity);
          command
              .getCreateBuilder()
              .setTemplateId(toIdentifier(entity.templateId()))
              .setCreateArguments(payload.getRecord());
          return submitCommands(actingParty, List.of(command.build()), commandId)
              .thenApply(submitResponse -> null);
        });
  }

  @WithSpan
  public <T extends Template, Result, C extends Choice<T, Result>>
      CompletableFuture<Result> exerciseAndGetResult(
          String actingParty, ContractId<T> contractId, C choice, String commandId) {
    return exerciseAndGetResult(actingParty, contractId, choice, commandId, List.of());
  }

  @WithSpan
  public <T extends Template, Result, C extends Choice<T, Result>>
      CompletableFuture<Result> exerciseAndGetResult(
          String actingParty,
          ContractId<T> contractId,
          C choice,
          String commandId,
          List<CommandsOuterClass.DisclosedContract> disclosedContracts) {
    var ctx =
        tracingCtx(
            logger,
            "Exercising choice",
            "commandId",
            commandId,
            "contractId",
            contractId.getContractId,
            "choiceName",
            choice.choiceName(),
            "templateId",
            choice.templateId().toString(),
            "actingParty",
            actingParty,
            "applicationId",
            APP_ID);
    return trace(
        ctx,
        () -> {
          CommandsOuterClass.Command.Builder cmdBuilder = CommandsOuterClass.Command.newBuilder();
          ValueOuterClass.Value payload =
              dto2Proto.choiceArgument(choice.templateId(), choice.choiceName()).convert(choice);

          cmdBuilder
              .getExerciseBuilder()
              .setTemplateId(toIdentifier(choice.templateId()))
              .setContractId(contractId.getContractId)
              .setChoice(choice.choiceName())
              .setChoiceArgument(payload);

          CommandsOuterClass.Commands.Builder commandsBuilder =
              CommandsOuterClass.Commands.newBuilder()
                  .setCommandId(commandId)
                  .addActAs(actingParty)
                  .addReadAs(actingParty)
                  .addCommands(cmdBuilder.build());

          if (disclosedContracts != null && !disclosedContracts.isEmpty()) {
            commandsBuilder.addAllDisclosedContracts(disclosedContracts);
          }

          var eventFormat =
              TransactionFilterOuterClass.EventFormat.newBuilder()
                  .putFiltersByParty(
                      actingParty, TransactionFilterOuterClass.Filters.newBuilder().build())
                  .build();
          var transactionShape =
              TransactionFilterOuterClass.TransactionShape.TRANSACTION_SHAPE_LEDGER_EFFECTS;
          var transactionFormat =
              TransactionFilterOuterClass.TransactionFormat.newBuilder()
                  .setEventFormat(eventFormat)
                  .setTransactionShape(transactionShape)
                  .build();
          CommandServiceOuterClass.SubmitAndWaitForTransactionRequest request =
              CommandServiceOuterClass.SubmitAndWaitForTransactionRequest.newBuilder()
                  .setCommands(commandsBuilder.build())
                  .setTransactionFormat(transactionFormat)
                  .build();

          addEventWithAttributes(Span.current(), "built ledger submit request", Map.of());
          logger.info("Submitting ledger command");
          return toCompletableFuture(
                  connection(actingParty).commands().submitAndWaitForTransaction(request))
              .thenApply(
                  response -> {
                    TransactionOuterClass.Transaction txTree = response.getTransaction();
                    long offset = txTree.getOffset();
                    String workflowId = txTree.getWorkflowId();
                    int eventCount = txTree.getEventsCount();
                    EventOuterClass.Event event = eventCount != 0 ? txTree.getEvents(0) : null;

                    Map<String, Object> completionAttrs = new HashMap<>();
                    completionAttrs.put("ledgerOffset", offset);
                    completionAttrs.put("workflowId", workflowId);

                    setSpanAttributes(Span.current(), completionAttrs);
                    logInfo(logger, "Exercised choice", completionAttrs);

                    ValueOuterClass.Value resultPayload =
                        event != null
                            ? event.getExercised().getExerciseResult()
                            : ValueOuterClass.Value.getDefaultInstance();

                    @SuppressWarnings("unchecked")
                    Result result =
                        (Result)
                            proto2Dto
                                .choiceResult(choice.templateId(), choice.choiceName())
                                .convert(resultPayload);
                    return result;
                  });
        });
  }

  @WithSpan
  public CompletableFuture<CommandSubmissionServiceOuterClass.SubmitResponse> submitCommands(
      String actingParty, List<CommandsOuterClass.Command> cmds, String commandId) {
    return submitCommands(actingParty, cmds, commandId, List.of());
  }

  @WithSpan
  public CompletableFuture<CommandSubmissionServiceOuterClass.SubmitResponse> submitCommands(
      String actingParty,
      List<CommandsOuterClass.Command> cmds,
      String commandId,
      List<CommandsOuterClass.DisclosedContract> disclosedContracts) {
    var ctx =
        tracingCtx(
            logger,
            "Submitting commands",
            "commands.count",
            cmds.size(),
            "commandId",
            commandId,
            "actingParty",
            actingParty,
            "applicationId",
            APP_ID);
    return trace(
        ctx,
        () -> {
          CommandsOuterClass.Commands.Builder commandsBuilder =
              CommandsOuterClass.Commands.newBuilder()
                  .setCommandId(commandId)
                  .addActAs(actingParty)
                  .addReadAs(actingParty)
                  .addAllCommands(cmds);

          if (disclosedContracts != null && !disclosedContracts.isEmpty()) {
            commandsBuilder.addAllDisclosedContracts(disclosedContracts);
          }

          CommandSubmissionServiceOuterClass.SubmitRequest request =
              CommandSubmissionServiceOuterClass.SubmitRequest.newBuilder()
                  .setCommands(commandsBuilder.build())
                  .build();

          return toCompletableFuture(connection(actingParty).submission().submit(request));
        });
  }

  private static <T> CompletableFuture<T> toCompletableFuture(
      ListenableFuture<T> listenableFuture) {
    CompletableFuture<T> completableFuture = new CompletableFuture<>();
    Futures.addCallback(
        listenableFuture,
        new FutureCallback<>() {
          @Override
          public void onSuccess(T result) {
            completableFuture.complete(result);
          }

          @Override
          public void onFailure(@Nonnull Throwable t) {
            completableFuture.completeExceptionally(t);
          }
        },
        MoreExecutors.directExecutor());
    return completableFuture;
  }

  private static ValueOuterClass.Identifier toIdentifier(Identifier id) {
    return ValueOuterClass.Identifier.newBuilder()
        .setPackageId(id.packageNameAsPackageId())
        .setModuleName(id.moduleName())
        .setEntityName(id.entityName())
        .build();
  }

  private static class Interceptor implements ClientInterceptor {
    private final Metadata.Key<String> AUTHORIZATION_HEADER =
        Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);
    private final TokenProvider tokenProvider;

    public Interceptor(TokenProvider tokenProvider) {
      this.tokenProvider = tokenProvider;
    }

    @Override
    public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
        MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
      ClientCall<ReqT, RespT> clientCall = next.newCall(method, callOptions);
      return new ForwardingClientCall.SimpleForwardingClientCall<>(clientCall) {
        @Override
        public void start(Listener<RespT> responseListener, Metadata headers) {
          headers.put(AUTHORIZATION_HEADER, "Bearer " + tokenProvider.getToken());
          super.start(responseListener, headers);
        }
      };
    }
  }
}
