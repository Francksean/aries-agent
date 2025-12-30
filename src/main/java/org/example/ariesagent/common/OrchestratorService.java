package org.example.ariesagent.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class OrchestratorService {
    @Value("${orchestrator.url}")
    private String orchestratorBaseUrl;

    private RestClient restClient;

    public OrchestratorService (){
        this.restClient = RestClient.builder()
                .baseUrl(orchestratorBaseUrl)
                .build();
    }

    /**
     * UNe fonction juste d'nevoi, pour le moment on se fout complètement de la réponse.
     * @param url
     * @param datas
     */
    public void sendDatasToOrchestrator(String url, Object datas){
        restClient.post()
                .uri(orchestratorBaseUrl + url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(datas)
                .retrieve()
                .body(Map.class);
    }
}
