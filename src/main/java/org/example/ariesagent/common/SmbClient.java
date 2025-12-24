package org.example.ariesagent.common;

import com.hierynomus.msdtyp.AccessMask;
import com.hierynomus.msfscc.FileAttributes;
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation;
import com.hierynomus.mssmb2.SMB2CreateDisposition;
import com.hierynomus.mssmb2.SMB2CreateOptions;
import com.hierynomus.mssmb2.SMB2ShareAccess;
import com.hierynomus.smbj.SMBClient;
import com.hierynomus.smbj.auth.AuthenticationContext;
import com.hierynomus.smbj.connection.Connection;
import com.hierynomus.smbj.session.Session;
import com.hierynomus.smbj.share.DiskShare;
import com.hierynomus.smbj.share.File;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.OutputStream;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Utilitaire minimal pour opérations simples sur partage SMB via SMBJ.
 * Méthodes : writeFile, deleteFile, readFile, exists, watchDirectory.
 */
@UtilityClass
@Slf4j
public class SmbClient {

    /**
     * Écrit (ou crée/écrase) un fichier sur le partage SMB.
     */
    public static void writeFile(String host, int port, String shareName, String path,
                                 byte[] content, String domain, String username, String password) throws IOException {
        SMBClient client = new SMBClient();
        try (Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(username, password.toCharArray(),
                    domain == null ? "" : domain);
            Session session = connection.authenticate(auth);
            log.info("Connected to {}:{}", host, port);
            try (DiskShare share = (DiskShare) session.connectShare(shareName)) {
                try (File file = share.openFile(
                        path,
                        EnumSet.of(AccessMask.GENERIC_WRITE),
                        EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        EnumSet.of(SMB2ShareAccess.FILE_SHARE_WRITE),
                        SMB2CreateDisposition.FILE_OVERWRITE_IF,
                        EnumSet.noneOf(SMB2CreateOptions.class)
                )) {
                    try (OutputStream os = file.getOutputStream()) {
                        os.write(content);
                        os.flush();
                    }
                }
            }
        } catch (Exception e) {
            log.error("Erreur writeFile sur SMB : {}", e.getMessage(), e);
            throw new IOException("Erreur writeFile SMB : " + e.getMessage(), e);
        } finally {
            client.close();
        }
    }

    /**
     * Lit le contenu complet d'un fichier depuis le partage SMB.
     */
    public static byte[] readFile(String host, int port, String shareName, String path,
                                  String domain, String username, String password) throws IOException {
        SMBClient client = new SMBClient();
        try (Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(username, password.toCharArray(),
                    domain == null ? "" : domain);
            Session session = connection.authenticate(auth);

            try (DiskShare share = (DiskShare) session.connectShare(shareName)) {
                try (File file = share.openFile(
                        path,
                        EnumSet.of(AccessMask.GENERIC_READ),
                        EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                        EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                        SMB2CreateDisposition.FILE_OPEN,
                        EnumSet.noneOf(SMB2CreateOptions.class)
                )) {
                    return file.getInputStream().readAllBytes();
                }
            }
        } catch (Exception e) {
            log.error("Erreur readFile sur SMB : {}", e.getMessage(), e);
            throw new IOException("Erreur readFile SMB : " + e.getMessage(), e);
        } finally {
            client.close();
        }
    }

    /**
     * Supprime un fichier dans le partage.
     */
    public static boolean deleteFile(String host, int port, String shareName, String path,
                                     String domain, String username, String password) throws IOException {
        SMBClient client = new SMBClient();
        try (Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(username, password.toCharArray(),
                    domain == null ? "" : domain);
            Session session = connection.authenticate(auth);

            try (DiskShare share = (DiskShare) session.connectShare(shareName)) {
                if (!share.fileExists(path)) {
                    return false;
                }
                share.rm(path);
                return true;
            }
        } catch (Exception e) {
            log.error("Erreur deleteFile sur SMB : {}", e.getMessage(), e);
            throw new IOException("Erreur deleteFile SMB : " + e.getMessage(), e);
        } finally {
            client.close();
        }
    }

    /**
     * Surveille un répertoire SMB et appelle un callback lorsqu'un nouveau fichier apparaît.
     * Note: Cette surveillance s'exécute dans un thread séparé et se termine après détection du premier nouveau fichier.
     */
    public static void watchDirectory(String host, int port, String shareName, String path,
                                      String domain, String username, String password,
                                      Consumer<String> onNewFile) {
        new Thread(() -> {
            Set<String> knownFiles = new HashSet<>();
            SMBClient client = new SMBClient();

            try (Connection connection = client.connect(host, port)) {
                AuthenticationContext auth = new AuthenticationContext(
                        username, password.toCharArray(), domain == null ? "" : domain
                );
                Session session = connection.authenticate(auth);

                try (DiskShare share = (DiskShare) session.connectShare(shareName)) {
                    // Premier scan pour initialiser les fichiers connus
                    List<FileIdBothDirectoryInformation> initialFiles = share.list(path);
                    for (var f : initialFiles) {
                        String name = f.getFileName();
                        if (!name.equals(".") && !name.equals("..")) {
                            knownFiles.add(name);
                        }
                    }

                    // Boucle de surveillance
                    while (true) {
                        List<FileIdBothDirectoryInformation> files = share.list(path);

                        for (var f : files) {
                            String name = f.getFileName();

                            if (name.equals(".") || name.equals("..")) continue;

                            if (!knownFiles.contains(name)) {
                                knownFiles.add(name);
                                onNewFile.accept(name);

                                // Arrêter la surveillance après le premier nouveau fichier
                                return;
                            }
                        }
                        Thread.sleep(2000);
                    }
                }
            } catch (Exception e) {
                log.error("Erreur watchDirectory : {}", e.getMessage(), e);
            } finally {
                client.close();
            }
        }).start();
    }

    /**
     * Vérifie si un fichier existe sur le partage.
     */
    public static boolean exists(String host, int port, String shareName, String path,
                                 String domain, String username, String password) throws IOException {
        SMBClient client = new SMBClient();
        try (Connection connection = client.connect(host, port)) {
            AuthenticationContext auth = new AuthenticationContext(username, password.toCharArray(),
                    domain == null ? "" : domain);
            Session session = connection.authenticate(auth);

            try (DiskShare share = (DiskShare) session.connectShare(shareName)) {
                return share.fileExists(path);
            }
        } catch (Exception e) {
            log.error("Erreur exists sur SMB : {}", e.getMessage(), e);
            throw new IOException("Erreur exists SMB : " + e.getMessage(), e);
        } finally {
            client.close();
        }
    }
}