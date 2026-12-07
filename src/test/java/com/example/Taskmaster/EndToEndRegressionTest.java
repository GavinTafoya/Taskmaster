package com.example.Taskmaster;

import com.example.Taskmaster.model.*;
import com.example.Taskmaster.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class EndToEndRegressionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private UserRepository userRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private TeamUserRepository teamUserRepository;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private StatusRepository statusRepository;
    @Autowired private TicketTypeRepository ticketTypeRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;

    @BeforeEach
    void setUp() {
        ticketRepository.deleteAll();
        teamUserRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        teamRepository.deleteAll();
        userRepository.deleteAll();

        if (statusRepository.count() == 0) {
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (0, 'Backlog')");
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (1, 'Wall')");
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (2, 'In progress')");
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (3, 'In Test')");
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (4, 'Approved')");
            jdbcTemplate.update("INSERT INTO statuses (id, name) VALUES (5, 'Done')");
        }

        if (ticketTypeRepository.count() == 0) {
            jdbcTemplate.update("INSERT INTO ticket_types (id, name) VALUES (1, 'Bug')");
            jdbcTemplate.update("INSERT INTO ticket_types (id, name) VALUES (2, 'Feature')");
            jdbcTemplate.update("INSERT INTO ticket_types (id, name) VALUES (3, 'Task')");
        }
    }

    private User createTestUser(String username, String email, String rawPassword) {
        User u = new User();
        u.setUsername(username);
        u.setEmailAddress(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setRole("USER");
        return userRepository.save(u);
    }

    @Test
    void unauthenticatedRequestsRedirectToLoginAndPublicEndpointsAreAccessible() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/profile"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/teams/manage"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/tickets/new"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/login")).andExpect(status().isOk()).andExpect(view().name("login"));
        mockMvc.perform(get("/register")).andExpect(status().isOk()).andExpect(view().name("register"));
        mockMvc.perform(get("/forgot-password")).andExpect(status().isOk()).andExpect(view().name("forgot-password"));
    }

    @Test
    void authControllerRegistrationValidationSuccessAndLoginFlow() throws Exception {
        // Validation error on mismatched passwords
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "alice")
                        .param("email", "alice@example.com")
                        .param("password", "secret123")
                        .param("confirmPassword", "different"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("userDto", "confirmPassword"));

        // Successful registration
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "alice")
                        .param("email", "alice@example.com")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?success"));

        User saved = userRepository.findByUsername("alice").orElseThrow();
        assertThat(passwordEncoder.matches("secret123", saved.getPassword())).isTrue();

        // Duplicate username/email rejected
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "alice")
                        .param("email", "alice@example.com")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(model().attributeHasFieldErrors("userDto", "username", "email"));

        // Login succeeds
        mockMvc.perform(formLogin("/login").user("alice").password("secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void passwordResetCompleteWorkflowEndToEnd() throws Exception {
        User bob = createTestUser("bob", "bob@example.com", "oldPass123");

        // Unknown email redirects cleanly without creating a token
        mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("email", "unknown@example.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?success"));
        assertThat(passwordResetTokenRepository.count()).isZero();

        // Valid email generates persisted reset token and redirects with flash attributes
        MvcResult forgotResult = mockMvc.perform(post("/forgot-password").with(csrf())
                        .param("email", "bob@example.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?success"))
                .andExpect(flash().attributeExists("resetToken", "resetUrl"))
                .andReturn();

        String generatedToken = (String) forgotResult.getFlashMap().get("resetToken");
        assertThat(generatedToken).isNotBlank();
        UUID tokenUuid = UUID.fromString(generatedToken);
        assertThat(passwordResetTokenRepository.findByToken(tokenUuid)).isPresent();

        // GET /reset-password with valid token renders form
        mockMvc.perform(get("/reset-password").param("token", generatedToken))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password"))
                .andExpect(model().attributeExists("resetPasswordDto"));

        // Mismatched passwords on POST /reset-password shows error and keeps token
        mockMvc.perform(post("/reset-password").with(csrf())
                        .param("token", generatedToken)
                        .param("password", "newPass456")
                        .param("confirmPassword", "mismatch456"))
                .andExpect(status().isOk())
                .andExpect(view().name("reset-password"))
                .andExpect(model().attributeHasFieldErrors("resetPasswordDto", "confirmPassword"));

        assertThat(passwordResetTokenRepository.findByToken(tokenUuid)).isPresent();

        // Valid reset updates password, consumes token, and redirects to /login?reset
        mockMvc.perform(post("/reset-password").with(csrf())
                        .param("token", generatedToken)
                        .param("password", "newPass456")
                        .param("confirmPassword", "newPass456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?reset"));

        // Token cannot be reused
        assertThat(passwordResetTokenRepository.findByToken(tokenUuid)).isEmpty();
        mockMvc.perform(get("/reset-password").param("token", generatedToken))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?invalidToken"));

        // Old password fails, new password succeeds
        mockMvc.perform(formLogin("/login").user("bob").password("oldPass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        mockMvc.perform(formLogin("/login").user("bob").password("newPass456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        User updatedBob = userRepository.findById(bob.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("newPass456", updatedBob.getPassword())).isTrue();
    }

    @Test
    void passwordResetRejectsInvalidAndExpiredTokens() throws Exception {
        User carol = createTestUser("carol", "carol@example.com", "carolPass1");

        // Malformed / nonexistent token redirects to /forgot-password?invalidToken
        mockMvc.perform(get("/reset-password").param("token", "not-a-valid-uuid"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?invalidToken"));

        mockMvc.perform(get("/reset-password").param("token", UUID.randomUUID().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?invalidToken"));

        // Expired token on GET
        UUID expiredUuid1 = UUID.randomUUID();
        PasswordResetToken expired = new PasswordResetToken();
        expired.setToken(expiredUuid1);
        expired.setUser(carol);
        expired.setExpiryDate(LocalDateTime.now().minusMinutes(5));
        passwordResetTokenRepository.save(expired);

        mockMvc.perform(get("/reset-password").param("token", expiredUuid1.toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?invalidToken"));

        assertThat(passwordResetTokenRepository.findByToken(expiredUuid1)).isEmpty();

        // Expired token on POST rejected and password unchanged
        UUID expiredUuid2 = UUID.randomUUID();
        PasswordResetToken expired2 = new PasswordResetToken();
        expired2.setToken(expiredUuid2);
        expired2.setUser(carol);
        expired2.setExpiryDate(LocalDateTime.now().minusMinutes(1));
        passwordResetTokenRepository.save(expired2);

        mockMvc.perform(post("/reset-password").with(csrf())
                        .param("token", expiredUuid2.toString())
                        .param("password", "newSecret999")
                        .param("confirmPassword", "newSecret999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/forgot-password?invalidToken"));

        User unchangedCarol = userRepository.findById(carol.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("carolPass1", unchangedCarol.getPassword())).isTrue();
    }

    @Test
    void profileControllerViewValidationAndUpdateFlow() throws Exception {
        createTestUser("dave", "dave@example.com", "davePass1");

        mockMvc.perform(get("/profile").with(user("dave")))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(model().attribute("username", "dave"));

        // Invalid email fails validation
        mockMvc.perform(post("/profile").with(user("dave")).with(csrf())
                        .param("firstName", "Dave")
                        .param("lastName", "Smith")
                        .param("emailAddress", "not-an-email"))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(model().attributeHasFieldErrors("userProfile", "emailAddress"));

        // Valid update saves to DB
        mockMvc.perform(post("/profile").with(user("dave")).with(csrf())
                        .param("firstName", "Dave")
                        .param("lastName", "Smith")
                        .param("emailAddress", "dave.smith@example.com"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile?success"));

        User updated = userRepository.findByUsername("dave").orElseThrow();
        assertThat(updated.getFirstName()).isEqualTo("Dave");
        assertThat(updated.getLastName()).isEqualTo("Smith");
        assertThat(updated.getEmailAddress()).isEqualTo("dave.smith@example.com");
    }

    @Test
    void teamControllerManageCreateInviteAndBoardFlow() throws Exception {
        User admin = createTestUser("teamadmin", "admin@example.com", "adminPass1");
        User member = createTestUser("teammember", "member@example.com", "memberPass1");

        mockMvc.perform(get("/teams/manage").with(user("teamadmin")))
                .andExpect(status().isOk())
                .andExpect(view().name("teams-manage"));

        // Blank team name triggers validation error
        mockMvc.perform(post("/teams/manage").with(user("teamadmin")).with(csrf())
                        .param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("teams-manage"))
                .andExpect(model().attributeHasFieldErrors("teamDto", "name"));

        // Create team
        mockMvc.perform(post("/teams/manage").with(user("teamadmin")).with(csrf())
                        .param("name", "Core Engineering"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teams/manage?success"));

        Team team = teamRepository.findAll().stream()
                .filter(t -> "Core Engineering".equals(t.getName()))
                .findFirst()
                .orElseThrow();

        TeamUser adminMembership = teamUserRepository.findByUserAndTeam(admin, team).orElseThrow();
        assertThat(adminMembership.getIsAdmin()).isEqualTo(1);

        // Add member
        mockMvc.perform(post("/teams/manage/add-member").with(user("teamadmin")).with(csrf())
                        .param("teamId", String.valueOf(team.getId()))
                        .param("username", "teammember"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/teams/manage?success"));

        TeamUser memberMembership = teamUserRepository.findByUserAndTeam(member, team).orElseThrow();
        assertThat(memberMembership.getIsAdmin()).isEqualTo(0);

        // View team board
        mockMvc.perform(get("/teams/" + team.getId() + "/board").with(user("teamadmin")))
                .andExpect(status().isOk())
                .andExpect(view().name("team-board"))
                .andExpect(model().attributeExists("team", "userTeams", "ticketPage"));
    }

    @Test
    void ticketAndHomeControllerFullLifecycleAndPermissionsFlow() throws Exception {
        User admin = createTestUser("lead", "lead@example.com", "leadPass1");
        User member = createTestUser("dev", "dev@example.com", "devPass1");

        Team team = new Team();
        team.setName("Backend Squad");
        team = teamRepository.save(team);

        TeamUser adminLink = new TeamUser();
        adminLink.setTeam(team);
        adminLink.setUser(admin);
        adminLink.setIsAdmin(1);
        teamUserRepository.save(adminLink);

        TeamUser memberLink = new TeamUser();
        memberLink.setTeam(team);
        memberLink.setUser(member);
        memberLink.setIsAdmin(0);
        teamUserRepository.save(memberLink);

        // GET /tickets/new
        mockMvc.perform(get("/tickets/new").with(user("lead")))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets-new"))
                .andExpect(model().attributeExists("ticketDto", "ticketTypes", "teams", "users"));

        // Validation failure on POST /tickets/new
        mockMvc.perform(post("/tickets/new").with(user("lead")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets-new"))
                .andExpect(model().attributeHasFieldErrors(
                        "ticketDto", "title", "description", "ticketTypeId", "teamId", "assigneeId", "dueDate"));

        // Valid ticket creation
        mockMvc.perform(post("/tickets/new").with(user("dev")).with(csrf())
                        .param("title", "Fix Nginx Forwarded Headers")
                        .param("description", "Ensure X-Forwarded-Proto is configured")
                        .param("ticketTypeId", "1")
                        .param("teamId", String.valueOf(team.getId()))
                        .param("assigneeId", String.valueOf(member.getId()))
                        .param("dueDate", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/new?success"));

        List<Ticket> tickets = ticketRepository.findAll();
        assertThat(tickets).hasSize(1);
        Ticket created = tickets.get(0);
        assertThat(created.getStatus().getId()).isEqualTo(0);

        // Home dashboard renders and filters tickets
        mockMvc.perform(get("/").with(user("dev")))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attributeExists("userTeams", "teams", "statuses", "users", "ticketPage"));

        mockMvc.perform(get("/")
                        .with(user("dev"))
                        .param("textSearch", "Nginx")
                        .param("teamId", String.valueOf(team.getId()))
                        .param("statusIds", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));

        // Ticket detail shows isAdmin=false for non-admin, true for admin
        mockMvc.perform(get("/tickets/" + created.getId()).with(user("dev")))
                .andExpect(status().isOk())
                .andExpect(view().name("ticket-detail"))
                .andExpect(model().attribute("isAdmin", false));

        mockMvc.perform(get("/tickets/" + created.getId()).with(user("lead")))
                .andExpect(status().isOk())
                .andExpect(view().name("ticket-detail"))
                .andExpect(model().attribute("isAdmin", true));

        // Update ticket status
        mockMvc.perform(post("/tickets/" + created.getId() + "/update")
                        .with(user("dev")).with(csrf())
                        .param("statusId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/" + created.getId() + "?success"));

        Ticket updated = ticketRepository.findById(created.getId()).orElseThrow();
        assertThat(updated.getStatus().getId()).isEqualTo(2);

        // Non-admin cannot delete ticket (403 Forbidden)
        mockMvc.perform(post("/tickets/" + created.getId() + "/delete")
                        .with(user("dev")).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(ticketRepository.findById(created.getId())).isPresent();

        // Admin can delete ticket
        mockMvc.perform(post("/tickets/" + created.getId() + "/delete")
                        .with(user("lead")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets?success"));
        assertThat(ticketRepository.findById(created.getId())).isEmpty();
    }
}
