package org.example.ariesagent.MWS.discovery;

import com.eviware.soapui.impl.WsdlInterfaceFactory;
import com.eviware.soapui.impl.wsdl.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Service simplifié pour la génération dynamique à partir de WSDL.
 * Plus besoin d'analyser en profondeur les paramètres, on se contente
 * de laisser SoapUI faire son travail et on retourne les résultats bruts.
 */
@Service
public class WsdlDiscoveryService {

    private static final Logger logger = LoggerFactory.getLogger(WsdlDiscoveryService.class);

    /**
     * Récupère uniquement les noms des opérations disponibles.
     * Beaucoup plus rapide que l'analyse complète car on ne parse
     * pas les schémas XSD en détail.
     */
    public List<String> getOperationNames(String wsdlUrl) {
        logger.info("Récupération des noms d'opérations pour: {}", wsdlUrl);

        List<String> operationNames = new ArrayList<>();
        WsdlProject project = null;

        try {
            project = new WsdlProject();
            WsdlInterface[] interfaces = WsdlInterfaceFactory.importWsdl(project, wsdlUrl, true);

            if (interfaces.length > 0) {
                WsdlInterface wsdlInterface = interfaces[0];

                for (int i = 0; i < wsdlInterface.getOperationCount(); i++) {
                    operationNames.add(wsdlInterface.getOperationAt(i).getName());
                }
            }

            logger.info("{} opération(s) trouvée(s)", operationNames.size());

        } catch (Exception e) {
            logger.error("Erreur lors de la lecture du WSDL", e);
            throw new RuntimeException("Impossible de lire le WSDL: " + e.getMessage());
        } finally {
            if (project != null) {
                project.release();
            }
        }

        return operationNames;
    }

    /**
     * Génère le template SOAP pour une opération spécifique.
     * Cette méthode sera appelée à chaque fois qu'un utilisateur
     * sélectionne une opération à tester.
     */
    public String generateTemplate(String wsdlUrl, String operationName) {
        logger.info("Génération du template pour {}/{}", wsdlUrl, operationName);

        WsdlProject project = null;

        try {
            project = new WsdlProject();
            WsdlInterface[] interfaces = WsdlInterfaceFactory.importWsdl(project, wsdlUrl, true);

            if (interfaces.length == 0) {
                throw new RuntimeException("Aucune interface trouvée dans le WSDL");
            }

            WsdlInterface wsdlInterface = interfaces[0];
            WsdlOperation operation = wsdlInterface.getOperationByName(operationName);

            if (operation == null) {
                throw new RuntimeException("Opération non trouvée: " + operationName);
            }

            // SoapUI génère le template automatiquement
            String template = operation.createRequest(true);

            logger.debug("Template généré: {} caractères", template.length());
            return template;

        } catch (Exception e) {
            logger.error("Erreur lors de la génération du template", e);
            throw new RuntimeException("Impossible de générer le template: " + e.getMessage());
        } finally {
            if (project != null) {
                project.release();
            }
        }
    }
}