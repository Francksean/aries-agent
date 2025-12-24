package org.example.ariesagent.MAK;

import org.springframework.stereotype.Component;

@Component
public class SimpleCorrelator implements Correlator {

    @Override
    public void sendKQLogLine(String rawLine) {
        // Pour l'instant, on log la ligne. Plus tard, on l'enverra via WebSocket/HTTP.
        System.out.println("[KQLOG] " + rawLine);
        // TODO: Intégrer la communication avec le WebSocketClient pour remonter la ligne au backend.
    }
}