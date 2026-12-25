package com.monprojet.gatewayservice;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Advisor-only orchestration of the bank customer API and Keycloak user provisioning.
 * Passwords are forwarded only to Keycloak, never persisted in Customer Service.
 */
@RestController
@RequestMapping("/api/client-access")
class ClientAccessController {
    private final RestClient keycloak;
    private final RestClient customers;
    private final String secret;
    private final String realm = "/admin/realms/ebank";

    ClientAccessController(
            @Value("${KEYCLOAK_INTERNAL_URL:http://localhost:8080}") String keycloakUrl,
            @Value("${CUSTOMER_URL:http://localhost:8056}") String customerUrl,
            @Value("${PROVISIONER_CLIENT_SECRET:}") String secret) {
        this.secret = secret;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(12));
        keycloak = RestClient.builder().baseUrl(keycloakUrl).requestFactory(factory).build();
        customers = RestClient.builder().baseUrl(customerUrl).requestFactory(factory).build();
    }

    record Registration(String name, String email, String username, String password) {}
    record Access(String username, String password) {}
    record BankCustomer(Long id, String name, String email) {}
    record Token(String access_token) {}
    record Result(Long customerId, String username) {}

    @PostMapping
    Mono<Result> create(@RequestBody Registration request) {
        return Mono.fromCallable(() -> {
            String name = clean(request.name());
            String email = clean(request.email());
            validate(name, email, request.username(), request.password());
            // Reserve a disabled identity before creating the bank record.
            String token = token();
            String userId = createDisabled(token, name, email, request.username(), request.password());
            BankCustomer bank = null;
            try {
                assignClient(token, userId);
                bank = customers.post().uri("/customers").contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("name", name, "email", email)).retrieve().body(BankCustomer.class);
                if (bank == null || bank.id() == null) throw new IllegalStateException("Missing customer");
                enable(token, userId);
                return new Result(bank.id(), request.username().trim());
            } catch (RuntimeException e) {
                cleanup(token, userId);
                if (bank != null && bank.id() != null) throw problem(HttpStatus.BAD_GATEWAY,
                        "La fiche client a été créée, mais pas son accès. Utilisez Créer un accès sur cette fiche.");
                if (e instanceof ResponseStatusException r) throw r;
                throw problem(HttpStatus.BAD_GATEWAY, "Impossible de finaliser la création. Vérifiez la liste des clients avant de réessayer.");
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/{customerId}")
    Mono<Result> existing(@PathVariable Long customerId, @RequestBody Access request) {
        return Mono.fromCallable(() -> {
            BankCustomer bank;
            try {
                bank = customers.get().uri("/customers/{id}", customerId).retrieve().body(BankCustomer.class);
            } catch (RestClientException e) {
                throw problem(HttpStatus.BAD_GATEWAY, "Fiche client introuvable ou service clients indisponible.");
            }
            if (bank == null || bank.id() == null) throw problem(HttpStatus.NOT_FOUND, "Client introuvable.");
            validate(bank.name(), bank.email(), request.username(), request.password());
            String token = token();
            String userId = createDisabled(token, bank.name(), bank.email(), request.username(), request.password());
            try {
                assignClient(token, userId);
                enable(token, userId);
                return new Result(bank.id(), request.username().trim());
            } catch (RuntimeException e) {
                cleanup(token, userId);
                if (e instanceof ResponseStatusException r) throw r;
                throw problem(HttpStatus.BAD_GATEWAY, "Impossible de finaliser l'accès Keycloak.");
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    private String token() {
        if (secret == null || secret.isBlank()) throw problem(HttpStatus.SERVICE_UNAVAILABLE, "Le compte technique Keycloak n'est pas configuré.");
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", "ebank-customer-provisioner");
        form.add("client_secret", secret);
        try {
            Token response = keycloak.post().uri("/realms/ebank/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Token.class);
            if (response == null || response.access_token() == null) throw new IllegalStateException("Missing token");
            return response.access_token();
        } catch (RuntimeException e) {
            throw problem(HttpStatus.SERVICE_UNAVAILABLE, "Compte technique Keycloak indisponible. Exécutez le script de configuration.");
        }
    }

    private String createDisabled(String token, String name, String email, String username, String password) {
        String[] parts = name.trim().split("\\s+", 2);
        try {
            ResponseEntity<Void> response = keycloak.post().uri(realm + "/users")
                    .headers(h -> h.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", username.trim(), "email", email.trim(), "firstName", parts[0],
                            "lastName", parts.length > 1 ? parts[1] : "-", "enabled", false, "emailVerified", false,
                            "credentials", List.of(Map.of("type", "password", "value", password, "temporary", false))))
                    .retrieve().toBodilessEntity();
            URI location = response.getHeaders().getLocation();
            if (location == null) throw problem(HttpStatus.BAD_GATEWAY, "Identité créée mais référence Keycloak non reçue. Vérifiez la console.");
            String path = location.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 409) throw problem(HttpStatus.CONFLICT,
                    "Cet identifiant ou cet e-mail est déjà utilisé dans Keycloak. Aucun compte existant n'a été modifié.");
            if (e.getStatusCode().value() == 403) throw problem(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le compte technique ne possède pas les droits de création. Exécutez le script de configuration.");
            if (e.getStatusCode().value() == 400) throw problem(HttpStatus.BAD_REQUEST, "Keycloak a refusé les informations ou le mot de passe.");
            throw problem(HttpStatus.BAD_GATEWAY, "Keycloak est indisponible.");
        } catch (RestClientException e) {
            throw problem(HttpStatus.BAD_GATEWAY, "Impossible de joindre Keycloak.");
        }
    }

    private void assignClient(String token, String userId) {
        Map<?,?> role = keycloak.get().uri(realm + "/roles/CLIENT")
                .headers(h -> h.setBearerAuth(token)).retrieve().body(Map.class);
        if (role == null || role.get("id") == null) throw problem(HttpStatus.SERVICE_UNAVAILABLE, "Le rôle CLIENT est absent.");
        keycloak.post().uri(realm + "/users/{id}/role-mappings/realm", userId)
                .headers(h -> h.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(List.of(Map.of("id", role.get("id"), "name", "CLIENT")))
                .retrieve().toBodilessEntity();
    }

    private void enable(String token, String userId) {
        keycloak.put().uri(realm + "/users/{id}", userId)
                .headers(h -> h.setBearerAuth(token)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", true))
                .retrieve().toBodilessEntity();
    }

    private void cleanup(String token, String userId) {
        // Compensate only for the newly created identity; never delete existing users.
        try { keycloak.delete().uri(realm + "/users/{id}", userId).headers(h -> h.setBearerAuth(token)).retrieve().toBodilessEntity(); }
        catch (RuntimeException ignored) { /* identity may remain disabled; inspect Keycloak admin */ }
    }

    private static void validate(String name, String email, String username, String password) {
        if (name == null || name.trim().length() < 2 || name.length() > 120)
            throw problem(HttpStatus.BAD_REQUEST, "Nom invalide.");
        if (email == null || email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw problem(HttpStatus.BAD_REQUEST, "Adresse e-mail invalide.");
        if (username == null || !username.trim().matches("[a-zA-Z0-9._-]{3,50}"))
            throw problem(HttpStatus.BAD_REQUEST, "Identifiant : 3 à 50 caractères (lettres, chiffres, point, tiret).");
        if (password == null || password.length() < 8 || password.length() > 128)
            throw problem(HttpStatus.BAD_REQUEST, "Mot de passe : 8 à 128 caractères.");
    }

    private static String clean(String value) { return Objects.toString(value, "").trim(); }
    private static ResponseStatusException problem(HttpStatus status, String message) { return new ResponseStatusException(status, message); }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String,String>> error(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", Objects.toString(e.getReason(), "Erreur de création d'accès.")));
    }
}
