package com.example.Taskmaster.controller;

import java.util.Optional;

import com.example.Taskmaster.model.User;
import com.example.Taskmaster.repository.UserRepository;
import com.example.Taskmaster.dto.UserRegistrationDto;
import com.example.Taskmaster.service.PasswordResetService;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.example.Taskmaster.dto.ForgotPasswordDto;
import com.example.Taskmaster.dto.ResetPasswordDto;
import com.example.Taskmaster.model.PasswordResetToken;


@Controller
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetService passwordResetService;

    @Autowired
    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder, PasswordResetService passwordResetService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/register")
    public String showRegistrationForm(Model model) {
        model.addAttribute("userDto", new UserRegistrationDto());
        return "register";
    }

    @PostMapping("/register")
    public String registerUserAccount(@Valid @ModelAttribute("userDto") UserRegistrationDto userDto,
                                      BindingResult result,
                                      Model model) {
        
        if (userRepository.existsByUsername(userDto.getUsername())) {
            result.rejectValue("username", null, "There is already an account registered with that username");
        }
        if (userRepository.existsByEmailAddressIgnoreCase(userDto.getEmail())) {
            result.rejectValue("email", null, "There is already an account registered with that email");
        }
        if (!userDto.getPassword().equals(userDto.getConfirmPassword())) {
            result.rejectValue("confirmPassword", null, "Passwords do not match");
        }

        if (result.hasErrors()) {
            return "register";
        }

        User user = new User();
        user.setUsername(userDto.getUsername());
        user.setEmailAddress(userDto.getEmail());
        user.setPassword(passwordEncoder.encode(userDto.getPassword()));
        user.setRole("USER");
        
        userRepository.save(user);

        return "redirect:/login?success";
    }

    @GetMapping("/forgot-password")
    public String showForgotPasswordForm(Model model) {
        model.addAttribute("forgotPasswordDto", new ForgotPasswordDto());
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String handleForgotPassword(@Valid @ModelAttribute("forgotPasswordDto") ForgotPasswordDto forgotPasswordDto,
                                        BindingResult result,
                                        RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) {
            return "forgot-password";
        }

        String email = forgotPasswordDto.getEmail().trim();
        Optional<User> userOpt = userRepository.findFirstByEmailAddressIgnoreCase(email);

        userOpt.ifPresent(user -> {
            PasswordResetToken resetToken = passwordResetService.createTokenForUser(user);
            String resetUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/reset-password")
                    .queryParam("token", resetToken.getToken())
                    .toUriString();
            redirectAttributes.addFlashAttribute("resetToken", resetToken.getToken().toString());
            redirectAttributes.addFlashAttribute("resetUrl", resetUrl);
        });

        return "redirect:/forgot-password?success";
    }

    @GetMapping("/reset-password")
    public String showResetPasswordForm(@RequestParam(value = "token", required = false) String token, Model model) {
        Optional<PasswordResetToken> tokenObj = passwordResetService.validateToken(token);

        if(tokenObj.isEmpty()) {
            model.addAttribute("tokenValid", false);
            model.addAttribute("tokenError", "Invalid or expired token");
            return "redirect:/forgot-password?invalidToken";
        }

        ResetPasswordDto dto = new ResetPasswordDto();
        dto.setToken(token);
        model.addAttribute("resetPasswordDto", dto);

        return "reset-password";
    }
    
    @PostMapping("/reset-password")
    public String handleResetPassword(@Valid @ModelAttribute("resetPasswordDto") ResetPasswordDto resetPasswordDto,
                                      BindingResult result,
                                      Model model) {

        if (resetPasswordDto.getPassword() != null && !resetPasswordDto.getPassword().equals(resetPasswordDto.getConfirmPassword())){
            result.rejectValue("confirmPassword", null, "Passwords do not match");
        }

        if (result.hasErrors()) {
            return "reset-password";
        }

        boolean success = passwordResetService.resetPassword(resetPasswordDto.getToken(), resetPasswordDto.getPassword());
        
        if (!success) {
            result.rejectValue("token", null, "Invalid or expired token");
            return "redirect:/forgot-password?invalidToken";
        }

        return "redirect:/login?reset";
    }
    
}
