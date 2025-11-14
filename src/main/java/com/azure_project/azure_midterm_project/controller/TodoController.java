package com.azure_project.azure_midterm_project.controller;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.security.keyvault.secrets.SecretClient;
import com.azure.security.keyvault.secrets.SecretClientBuilder;
import com.azure_project.azure_midterm_project.model.Todo;
import com.azure_project.azure_midterm_project.repo.TodoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

@RestController
@RequestMapping("/todos")
public class TodoController {

    private final TodoRepository todoRepository;

    // Key Vault + DB bağlantısı için alanlar
    private final SecretClient secretClient;
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPass;

    @Autowired
    public TodoController(TodoRepository todoRepository) {
        this.todoRepository = todoRepository;

        // KEYVAULT_URL ortam değişkeninden okunacak
        String kvUrl = System.getenv("KEYVAULT_URL");
        if (kvUrl == null || kvUrl.isEmpty()) {
            // KV URL yoksa secretClient ve DB bilgilerini null bırakıyoruz
            this.secretClient = null;
            this.jdbcUrl = null;
            this.dbUser = null;
            this.dbPass = null;
        } else {
            // 1) Key Vault client oluştur
            this.secretClient = new SecretClientBuilder()
                    .vaultUrl(kvUrl)
                    .credential(new DefaultAzureCredentialBuilder().build())
                    .buildClient();

            // 2) Secret'ları Key Vault'tan çek
            // KV içinde bu isimlerle secret oluşturduğunu varsayıyoruz:
            // DB-HOST, DB-USER, DB-PASSWORD, DB-NAME
            String dbHost = secretClient.getSecret("DB-HOST").getValue();
            this.dbUser = secretClient.getSecret("DB-USER").getValue();
            this.dbPass = secretClient.getSecret("DB-PASSWORD").getValue();
            String dbName = secretClient.getSecret("DB-NAME").getValue();

            // 3) JDBC URL oluştur
            this.jdbcUrl = String.format(
                    "jdbc:postgresql://%s:5432/%s?sslmode=require",
                    dbHost,
                    dbName
            );
        }
    }

    // --- Normal TODO CRUD endpoint'leri ---

    @GetMapping
    public List<Todo> getAllTodos() {
        return todoRepository.findAll();
    }

    @PostMapping
    public Todo createTodo(@RequestBody Todo todo) {
        return todoRepository.save(todo);
    }

    @PutMapping("/{id}/toggle")
    public ResponseEntity<Todo> toggleTodo(@PathVariable Long id) {
        return todoRepository.findById(id).map(todo -> {
            todo.setDone(!todo.isDone());
            todoRepository.save(todo);
            return ResponseEntity.ok(todo);
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTodo(@PathVariable Long id) {
        return todoRepository.findById(id).map(todo -> {
            todoRepository.delete(todo);
            return ResponseEntity.ok().<Void>build();
        }).orElse(ResponseEntity.notFound().build());
    }

    // --- Key Vault + PostgreSQL health check endpoint'i ---

    @GetMapping("/db-health")
    public String checkDbHealth() {
        if (secretClient == null || jdbcUrl == null || dbUser == null || dbPass == null) {
            return "HATA: KEYVAULT_URL veya DB secret'ları düzgün ayarlanmamış.";
        }

        try (Connection conn = DriverManager.getConnection(jdbcUrl, dbUser, dbPass);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT version();")) {

            if (rs.next()) {
                String dbVersion = rs.getString(1);
                return "BAŞARILI ✅ Key Vault + PostgreSQL bağlantısı OK. Sürüm: " + dbVersion;
            } else {
                return "BAĞLANTI OK ✅ fakat sürüm bilgisi alınamadı.";
            }

        } catch (Exception e) {
            return "HATA ❌ DB bağlantı hatası: " + e.getClass().getSimpleName() + " - " + e.getMessage();
        }
    }
}
