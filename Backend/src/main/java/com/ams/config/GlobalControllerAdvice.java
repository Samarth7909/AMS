package com.ams.config;

import com.ams.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@ControllerAdvice
@RequiredArgsConstructor
public class GlobalControllerAdvice {

    private final SettingService settingService;

    @ModelAttribute
    public void addGlobals(Model model) {
        try {
            model.addAttribute("settings", settingService.all());
        } catch (Exception ignored) {
            // DB not yet available during install
        }
    }
}
