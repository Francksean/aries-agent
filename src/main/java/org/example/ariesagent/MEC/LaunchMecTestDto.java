package org.example.ariesagent.MEC;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@Data
public class LaunchMecTestDto {
    // Fichier à soumettre
    @NotNull(message = "File is required")
    private MultipartFile file;

    @NotNull(message = "Session ID is required")
    private UUID sessionId;

    // Configuration du répertoire de dépôt (Deposit)
    @NotBlank(message = "Deposit host is required")
    private String dHost;

    @NotBlank(message = "Deposit share name is required")
    private String dShareName;

    @NotBlank(message = "Deposit path is required")
    private String dPath;

    // Configuration du répertoire de récupération (Retrieve)
    @NotBlank(message = "Retrieval host is required")
    private String rHost;

    @NotBlank(message = "Retrieval share name is required")
    private String rShareName;

    @NotBlank(message = "Retrieval path is required")
    private String rPath;
}