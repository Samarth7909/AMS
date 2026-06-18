package com.ams.service;

import com.ams.model.Setting;
import com.ams.repository.SettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SettingService {

    private final SettingRepository repo;

    public Map<String, String> all() {
        return repo.findAll().stream()
                .collect(Collectors.toMap(Setting::getSettingKey, s -> s.getSettingValue() != null ? s.getSettingValue() : ""));
    }

    public String get(String key, String defaultValue) {
        return repo.findBySettingKey(key).map(Setting::getSettingValue).orElse(defaultValue);
    }

    public String get(String key) {
        return get(key, "");
    }

    @Transactional
    public void set(String key, String value) {
        Setting s = repo.findBySettingKey(key).orElseGet(() -> {
            Setting n = new Setting();
            n.setSettingKey(key);
            return n;
        });
        s.setSettingValue(value);
        repo.save(s);
    }
}
