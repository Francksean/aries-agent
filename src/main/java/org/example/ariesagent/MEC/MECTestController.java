package org.example.ariesagent.MEC;

import lombok.extern.slf4j.Slf4j;
import org.example.ariesagent.common.LogCollector;
import org.example.ariesagent.common.OrchestratorService;
import org.example.ariesagent.common.SmbClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Controller
@RequestMapping("/mec")
@Slf4j
public class MECTestController {

    @Autowired
    private SimpMessagingTemplate brokerMessagingTemplate;

    @Autowired
    private OrchestratorService orchestratorService;

    @Value("${mec.smb.user}")
    private String smbUser;

    @Value("${mec.smb.password}")
    private String smbPassword;

    @Value("${mec.merged.logs.path}")
    private String mecLogPath;

    // Stockage des sessions de test en cours
    private final Map<String, TestSession> activeSessions = new ConcurrentHashMap<>();


    @PostMapping(path = "/launch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> launchTest(@ModelAttribute LaunchMecTestDto datas) {
        String sessionId = String.valueOf(datas.getSessionId());

        try {

            // on lance le chrono
            Instant launhInstant = Instant.now();

            log.info("DTO = {}", datas);


            log.info("=".repeat(20));
            log.info("======== DEMARRAGE DU PROGRAMME ==========");
            log.info("=".repeat(20));
            // 1. Démarrer le LogCollector pour surveiller les logs
            LogCollector logCollector = new LogCollector(
                    "HAPPI_FR",
                    445,
                    "sandbox",
                    null,
                    mecLogPath,
                    smbUser,
                    smbPassword
            );


            // 2. Écrire le fichier dans le répertoire de dépôt
            byte[] fileContent = datas.getFile().getBytes();
            String finalPath = datas.getDPath() + "\\" + datas.getFile().getOriginalFilename();
            SmbClient.writeFile(
                    datas.getDHost(),
                    445,
                    datas.getDShareName(),
                    finalPath,
                    fileContent,
                    null,
                    smbUser,
                    smbPassword
            );

            // Notifier que le fichier a été soumis
            brokerMessagingTemplate.convertAndSend("/topic/status/" + sessionId,
                    "file_submitted");

            // Lancer le collecteur de logs
            logCollector.start((line) -> {
                log.info("NOUVELLE LIGNE A ENVOYER : ");
                log.info(line);
                brokerMessagingTemplate.convertAndSend("/topic/logs/" + sessionId, line);
            });

            // 3. Lancer la surveillance du répertoire de récupération
            SmbClient.watchDirectory(
                    datas.getRHost(),
                    445,
                    datas.getRShareName(),
                    datas.getRPath(),
                    null,
                    smbUser,
                    smbPassword,
                    (filename) -> {

                        // on récupère l'instant de la fin de l'exécution
                        Instant endInstant = Instant.now();

                        // on fit la différence en secondes
                        int secondsDifference = (int) ChronoUnit.SECONDS.between(launhInstant, endInstant);


                        log.info("Nouveau fichier détecté : {}", filename);

                        // Notifier qu'un fichier est récupérable
                        brokerMessagingTemplate.convertAndSend("/topic/status/" + sessionId,
                                "file_retrievable"
                        );

                        Map<String, String> ODatas = new HashMap<>();
                        ODatas.put("filename", filename);
                        ODatas.put("duration", String.valueOf(secondsDifference));

                        // Allez hop on expédie les données.
                        orchestratorService.sendDatasToOrchestrator("/result/" + sessionId, ODatas);

                        // Arrêter le LogCollector
                        logCollector.stop();

                        // Stocker les informations de session pour récupération ultérieure
                        TestSession session = new TestSession(
                                datas.getRHost(),
                                datas.getRShareName(),
                                datas.getRPath() + "/" + filename,
                                filename
                        );
                        activeSessions.put(sessionId, session);
                    }
            );

            return ResponseEntity.ok(Map.of("sessionId", sessionId));

        } catch (IOException e) {
            log.error("Erreur lors du lancement du test : {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Erreur lors du lancement du test : " + e.getMessage()));
        }
    }

    @GetMapping("/download/{sessionId}")
    public ResponseEntity<Resource> downloadResult(@PathVariable String sessionId) {
        TestSession session = activeSessions.get(sessionId);

        if (session == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] fileContent = readFile(
                    session.host(),
                    session.shareName(),
                    session.path(),
                    smbUser,
                    smbPassword
            );

            ByteArrayResource resource = new ByteArrayResource(fileContent);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + session.filename() + "\"")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(fileContent.length)
                    .body(resource);

        } catch (IOException e) {
            log.error("Erreur lors de la récupération du fichier : {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/status/{sessionId}")
    @ResponseBody
    public ResponseEntity<?> getStatus(@PathVariable String sessionId) {
        TestSession session = activeSessions.get(sessionId);

        if (session == null) {
            return ResponseEntity.ok(Map.of("status", "unknown"));
        }

        return ResponseEntity.ok(Map.of(
                "status", "completed",
                "filename", session.filename()
        ));
    }

    private String generateSessionId() {
        return "session_" + System.currentTimeMillis();
    }

    private byte[] readFile(String host, String shareName, String path,
                            String username, String password) throws IOException {
        return SmbClient.readFile(host, 445, shareName, path, null, username, password);
    }

    // Classe interne pour stocker les informations de session
    private record TestSession(String host, String shareName, String path, String filename) {
    }
}