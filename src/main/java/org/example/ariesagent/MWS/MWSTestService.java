package org.example.ariesagent.MWS;

import com.eviware.soapui.impl.WsdlInterfaceFactory;
import com.eviware.soapui.impl.wsdl.*;
import com.eviware.soapui.model.iface.Response;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Agent d'exécution de tests MWS utilisant l'API SoapUI.
 * Cet agent reçoit des demandes de test de l'orchestrateur,
 * les exécute contre les services MWS, et retourne les résultats.
 */
@Service
@Slf4j
public class MWSTestService {
    @Autowired
    private SimpMessagingTemplate brokerMessagingTemplate;

    /**
     * Exécute un test MWS en créant dynamiquement une requête SoapUI.
     * <p>
     * Cette méthode illustre le cœur de votre agent. Elle prend les informations
     * de test envoyées par l'orchestrateur et les transforme en une exécution
     * SoapUI concrète. La magie ici est que SoapUI fait tout le travail SOAP
     * complexe pour nous.
     *
     * @param testRequest Les détails du test à exécuter
     * @return Le résultat du test incluant la réponse SOAP et les métriques
     */
    public MWSTestResult executeTest(MWSTestRequestDto testRequest) {
        log.info("Début de l'exécution du test pour le service: {}",
                testRequest.getServiceName());

        WsdlProject project = null;
        MWSTestResult result = new MWSTestResult();
        result.setServiceName(testRequest.getServiceName());
        result.setOperationName(testRequest.getOperationName());
        result.setStartTime(System.currentTimeMillis());

        try {
            // Étape 1: Création d'un projet SoapUI en mémoire
            // Nous créons un projet temporaire qui n'est jamais sauvegardé sur disque.
            // Ce projet existe uniquement le temps de notre test.
            project = new WsdlProject();

            // Étape 2: Import du WSDL du service MWS
            // SoapUI va lire le WSDL et comprendre automatiquement la structure
            // du service, ses opérations disponibles, et les formats de requête/réponse.
            WsdlInterface[] interfaces = WsdlInterfaceFactory.importWsdl(
                    project,
                    testRequest.getWsdlUrl(),
                    true  // Import avec toutes les dépendances
            );

            if (interfaces.length == 0) {
                throw new RuntimeException("Aucune interface trouvée dans le WSDL: "
                        + testRequest.getWsdlUrl());
            }

            WsdlInterface wsdlInterface = interfaces[0];
            log.debug("Interface WSDL chargée: {}", wsdlInterface.getName());
            
            // Étape 3: Récupération de l'opération spécifique à tester
            // Par exemple, si l'utilisateur veut tester "GetBasicData", nous
            // récupérons cette opération depuis le WSDL.
            WsdlOperation operation = wsdlInterface.getOperationByName(
                    testRequest.getOperationName()
            );

            if (operation == null) {
                throw new RuntimeException("Opération non trouvée: "
                        + testRequest.getOperationName());
            }

            // Étape 4: Création d'une requête pour cette opération
            // SoapUI génère automatiquement une requête SOAP template avec
            // tous les éléments XML nécessaires. Nous allons ensuite injecter
            // les valeurs fournies par l'utilisateur.
            WsdlRequest request = operation.addNewRequest("DynamicTestRequest");

            // Étape 5: Configuration de la requête avec les paramètres utilisateur
            // Ici, nous prenons le corps SOAP fourni par l'utilisateur via l'UI
            // et nous l'injectons dans la requête. L'utilisateur a fourni soit
            // un XML complet, soit des paires clé-valeur que nous avons transformées
            // en XML au niveau de l'orchestrateur.
            request.setRequestContent(testRequest.getRequestBody());

            // Configuration de l'endpoint (URL du service MWS)
            request.setEndpoint(testRequest.getEndpointUrl());

            // Configuration de l'authentification HTTP Basic
            // Les credentials sont fournis par l'orchestrateur, qui les a
            // potentiellement récupérés d'un coffre-fort de secrets.
            request.setUsername(testRequest.getUsername());
            request.setPassword(testRequest.getPassword());

            // Configuration des timeouts pour éviter que le test ne bloque indéfiniment
            request.setTimeout(String.valueOf(testRequest.getTimeoutMillis()));

            log.info("Envoi de la requête SOAP vers: {}", testRequest.getEndpointUrl());


            // Étape 6: Exécution de la requête
            // C'est ici que la magie opère. SoapUI va envoyer la requête SOAP,
            // gérer toute la négociation HTTP, parser la réponse XML, et nous
            // retourner un objet Response structuré.
            WsdlSubmit<?> submit = request.submit(new WsdlSubmitContext(request), false);

            Response response = submit.getResponse();

            long endTime = System.currentTimeMillis();
            result.setEndTime(endTime);
            result.setDurationMillis(endTime - result.getStartTime());

            // Étape 7: Extraction des informations de la réponse
            // Nous capturons tout ce qui pourrait être utile pour l'utilisateur:
            // le code HTTP, les en-têtes, le corps de la réponse, et le temps d'exécution.
            if (response != null) {
//                result.setHttpStatus(response.getStatusCode());
                result.setResponseBody(response.getContentAsString());
                result.setResponseHeaders(response.getResponseHeaders().toStringToStringMap());
                result.setTimeTaken(response.getTimeTaken());

                // Détermination du statut du test
                // Un test est considéré réussi si le code HTTP est 200 et qu'il
                // n'y a pas de SOAP Fault dans la réponse.
                boolean isSuccess = !response.getContentAsString().contains("soap:Fault");
                result.setSuccess(isSuccess);

                if (!isSuccess) {
                    result.setErrorMessage("SOAP Fault détecté dans la réponse");
                }

                log.info("Test terminé avec succès !");
            } else {
                result.setSuccess(false);
                result.setErrorMessage("Aucune réponse reçue du serveur MWS");
            }

        } catch (Exception e) {
            // Gestion des erreurs: timeouts, erreurs réseau, WSDL invalide, etc.
            log.error("Erreur lors de l'exécution du test MWS", e);
            result.setSuccess(false);
            result.setErrorMessage("Erreur d'exécution: " + e.getMessage());
            result.setExceptionStackTrace(getStackTraceAsString(e));
            result.setEndTime(System.currentTimeMillis());
        } finally {
            // Nettoyage: libération des ressources SoapUI
            if (project != null) {
                project.release();
            }
        }

        return result;
    }

    private String getStackTraceAsString(Exception e) {
        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
