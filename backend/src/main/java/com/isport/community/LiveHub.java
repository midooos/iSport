package com.isport.community;

import java.util.*;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

// Only invalidations travel here. Clients still have to authenticate and refetch protected data.
@RestController
public class LiveHub {
    private final Map<Long,Set<DeferredResult<Signal>>> listeners = new HashMap<>();
    private final Map<Long,String> revisions = new LinkedHashMap<>(32,0.75f,true);
    private final String epoch = UUID.randomUUID().toString();

    public record Signal(String cursor, String kind) {}
    @GetMapping("/api/live")
    public synchronized DeferredResult<Signal> listen(@AuthenticationPrincipal Long uid,
            @RequestParam(defaultValue="") String since) {
        var current = revisions.getOrDefault(uid,epoch);
        var response = new DeferredResult<Signal>(20000L,new Signal(current,"timeout"));
        if (!since.equals(current)) {
            response.setResult(new Signal(current,"sync"));
        } else {
            var list = listeners.computeIfAbsent(uid,k->new LinkedHashSet<>());
            if(list.size()>=8) list.iterator().next().setResult(new Signal(current,"retry"));
            list.add(response);
            response.onCompletion(()->remove(uid,response));
        }
        return response;
    }

    private synchronized void remove(Long uid, DeferredResult<Signal> response) {
        var list=listeners.get(uid);
        if(list!=null && list.remove(response) && list.isEmpty()) listeners.remove(uid);
    }

    private synchronized void publish(Long uid) {
        var next=UUID.randomUUID().toString();
        revisions.put(uid,next);
        if(revisions.size()>10000) revisions.remove(revisions.keySet().iterator().next());
        var pending=listeners.remove(uid);
        if(pending!=null) pending.forEach(r->r.setResult(new Signal(next,"sync")));
    }

    public void changed(Long uid) {
        if(TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { publish(uid); }
            });
        } else publish(uid);
    }
}
