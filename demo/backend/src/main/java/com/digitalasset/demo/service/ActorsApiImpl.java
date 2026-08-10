package com.digitalasset.demo.service;

import static com.digitalasset.demo.service.ServiceUtils.traceServiceCallAsync;
import static com.digitalasset.demo.utility.TracingUtils.tracingCtx;

import com.digitalasset.demo.api.ActorsApi;
import com.digitalasset.demo.config.LeasingParties;
import com.digitalasset.demo.identity.ActingParty;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.openapitools.model.Actor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Who is in this deal: the three organisations, read from configuration.
 *
 * <p>Two answers from one list. {@code /actors} is the cast, the same on every door and scoped to
 * nobody; {@code /actors/current} is which of them this door is, which is the whole of identity in
 * this application now that there is no login. Contrast every vehicle endpoint, which reads a
 * particular party's contracts and so can only answer for the acting one.
 */
@Controller
@RequestMapping("${openapi.asset.base-path:}")
public class ActorsApiImpl implements ActorsApi {
  private static final Logger logger = LoggerFactory.getLogger(ActorsApiImpl.class);
  private final LeasingParties parties;
  private final ActingParty acting;

  @Autowired
  public ActorsApiImpl(LeasingParties parties, ActingParty acting) {
    this.parties = parties;
    this.acting = acting;
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<List<Actor>>> listActors() {
    var ctx = tracingCtx(logger, "listActors");
    return traceServiceCallAsync(
        ctx,
        () ->
            CompletableFuture.supplyAsync(
                () ->
                    ResponseEntity.ok(
                        parties.active().stream().map(ActorsApiImpl::toApi).toList())));
  }

  @Override
  @WithSpan
  public CompletableFuture<ResponseEntity<Actor>> getCurrentActor() {
    // On the request thread, like every other read of the acting party: the door is a
    // request header, and traceServiceCallAsync does not carry the request with it.
    Actor self = toApi(acting.organisation());
    var ctx = tracingCtx(logger, "getCurrentActor", "party", self.getParty());
    return traceServiceCallAsync(
        ctx, () -> CompletableFuture.supplyAsync(() -> ResponseEntity.ok(self)));
  }

  private static Actor toApi(LeasingParties.Deployment d) {
    return new Actor(d.getParty(), d.getRole(), d.getName());
  }
}
