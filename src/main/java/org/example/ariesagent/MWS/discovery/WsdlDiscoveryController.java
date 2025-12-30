package org.example.ariesagent.MWS.discovery;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller simplifié pour la découverte dynamique de WSDL.
 * Dans cette approche, nous ne retournons que les informations
 * nécessaires à l'instant T, sans jamais les persister.
 */
@RestController
@RequestMapping("/wsdl")
public class WsdlDiscoveryController {

    @Autowired
    private WsdlDiscoveryService discoveryService;

    /**
     * Liste les opérations disponibles dans un WSDL.
     * Cette méthode est appelée quand l'utilisateur sélectionne un programme
     * et un environnement, pour lui afficher les opérations disponibles.
     *
     * L'information retournée est légère : juste les noms des opérations
     * et éventuellement leur description.
     */
    @GetMapping("/operations")
    public ResponseEntity<List<String>> listOperations(@RequestParam String wsdlUrl) {
        try {
            List<String> operations = discoveryService.getOperationNames(wsdlUrl);
            return ResponseEntity.ok(operations);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * Génère le template SOAP pour une opération spécifique.
     * Cette méthode est appelée quand l'utilisateur sélectionne une opération,
     * pour lui fournir le XML template qu'il va remplir.
     */
    @GetMapping("/template")
    public ResponseEntity<String> getOperationTemplate(
            @RequestParam String wsdlUrl,
            @RequestParam String operationName) {

        try {
            String template = discoveryService.generateTemplate(wsdlUrl, operationName);
            return ResponseEntity.ok(template);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }
}
