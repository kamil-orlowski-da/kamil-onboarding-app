package com.digitalasset.demo.service;

import static com.digitalasset.demo.service.ServiceUtils.traceServiceCallAsync;
import static com.digitalasset.demo.utility.TracingUtils.tracingCtx;

import com.digitalasset.demo.api.ActorsApi;
import com.digitalasset.demo.config.LeasingParties;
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
 * <p>Unauthenticated, and not scoped to an acting party. It is the login screen's counterpart —
 * before you have picked a party you need to see which ones there are — and it discloses nothing a
 * party id does not already disclose. Contrast every vehicle endpoint, which is authenticated
 * because it reads a particular party's contracts.
 */
@Controller
@RequestMapping("${openapi.asset.base-path:}")
public class ActorsApiImpl implements ActorsApi {
  private static final Logger logger = LoggerFactory.getLogger(ActorsApiImpl.class);
  private final LeasingParties parties;

  @Autowired
  public ActorsApiImpl(LeasingParties parties) {
    this.parties = parties;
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
                        parties.active().stream()
                            .map(d -> new Actor(d.getParty(), d.getRole(), d.getName()))
                            .toList())));
  }
}
