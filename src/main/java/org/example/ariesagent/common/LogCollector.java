package org.example.ariesagent.common;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.msfscc.FileAttributes;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2CreateOptions;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.smbj.SMBClient;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.connection.Connection;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.DiskShare;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.function.Consumer;

@Slf4j
@Data
public class LogCollector {

    private final String host;
    private final int port;
    private final String shareName;


    private String path;

    private final String domain;
    private final String username;
    private final String password;
    private volatile boolean isRunning;
    private Thread watchThread;

    public LogCollector(String host, int port, String shareName,
                        String domain, String path, String username, String password) {
        this.host = host;
        this.port = port;
        this.shareName = shareName;
        this.domain = domain;
        this.path = path;
        this.username = username;
        this.password = password;
        this.isRunning = false;
    }

    /**
     * Démarre la surveillance du fichier de log et envoie les nouvelles lignes via callback
     */
    public void start(Consumer<String> onNewLine) {
        if (isRunning) {
            log.warn("LogCollector déjà en cours d'exécution");
            return;
        }

        isRunning = true;
        watchThread = new Thread(() -> watchLogFile(onNewLine));
        watchThread.start();
    }

    /**
     * Arrête la surveillance du fichier de log
     */
    public void stop() {
        log.info("=".repeat(20));
        log.info("ARRET DE L'INSPECTION DES LOGS");
        log.info("=".repeat(20));
        isRunning = false;
        if (watchThread != null) {
            watchThread.interrupt();
        }
    }

    private void watchLogFile(Consumer<String> onNewLine) {
        SMBClient client = new SMBClient();

        try (Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(
                    username, password.toCharArray(), domain == null ? "" : domain
            );
            Session session = connection.authenticate(auth);
            log.info("log collector Connected to " + host + ":" + port + " sur le fichier " + shareName + "\\" + path);
            try (DiskShare share = (DiskShare) session.connectShare(shareName)) {

                // Attendre que le fichier existe
                while (isRunning && !share.fileExists(path)) {
                    Thread.sleep(500);
                }

                if (!isRunning) return;

                try (com.hierynomus.smbj.share.File file = share.openFile(
                        path,
                        EnumSet.of(AccessMask.GENERIC_READ),
                        EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ, SMB2ShareAccess.FILE_SHARE_WRITE),
                        SMB2CreateDisposition.FILE_OPEN,
                        EnumSet.noneOf(SMB2CreateOptions.class)
                )) {
                    long lastPosition = 0;

                    while (isRunning) {
                        long currentSize = file.getFileInformation().getStandardInformation().getEndOfFile();

                        if (currentSize > lastPosition) {
                            byte[] buffer = new byte[(int) (currentSize - lastPosition)];
                            file.read(buffer, lastPosition);

                            String newContent = new String(buffer, StandardCharsets.UTF_8);
                            log.info("=".repeat(20));
                            log.info("NEW CONTENT");
                            log.info(newContent);
                            log.info("=".repeat(20));
                            for (String line : newContent.split("\\r?\\n")) {
                                if (!line.trim().isEmpty()) {
                                    onNewLine.accept(line);
                                }
                            }
                            lastPosition = currentSize;
                        }

                        Thread.sleep(100); // Vérifier toutes les 0.1 seconde
                    }
                }
            }
        } catch (InterruptedException e) {
            log.info("LogCollector interrompu");
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Erreur dans LogCollector : {}", e.getMessage(), e);
        } finally {
            client.close();
        }
    }
}