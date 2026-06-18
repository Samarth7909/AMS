package com.ams.service;

import com.ams.model.ApiToken;
import com.ams.repository.ApiTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ApiTokenService {

    private final ApiTokenRepository repo;

    public List<ApiToken> all() { return repo.findAllByOrderByCreatedAtDesc(); }

    @Transactional
    public ApiToken create(String name, String plainToken, String scopes, Long createdBy) {
        ApiToken t = new ApiToken();
        t.setName(name);
        t.setTokenHash(sha256(plainToken));
        t.setTokenHint(plainToken.substring(0, Math.min(8, plainToken.length())) + "..." + plainToken.substring(Math.max(0, plainToken.length() - 4)));
        t.setScopes(scopes);
        t.setCreatedBy(createdBy);
        return repo.save(t);
    }

    @Transactional
    public Optional<ApiToken> findByToken(String plainToken) {
        return repo.findByTokenHash(sha256(plainToken)).map(t -> {
            t.setLastUsedAt(LocalDateTime.now());
            return repo.save(t);
        });
    }

    @Transactional
    public void delete(Long id) { repo.deleteById(id); }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes()));
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
