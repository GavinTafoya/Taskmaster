package com.example.Taskmaster.controller;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;

import com.example.Taskmaster.repository.TeamUserRepository;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import com.example.Taskmaster.dto.TicketDto;
import com.example.Taskmaster.model.Ticket;
import com.example.Taskmaster.model.Status;
import com.example.Taskmaster.model.User;
import com.example.Taskmaster.repository.StatusRepository;
import com.example.Taskmaster.repository.TeamRepository;
import com.example.Taskmaster.repository.TicketRepository;
import com.example.Taskmaster.repository.TicketTypeRepository;
import com.example.Taskmaster.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestBody;


@Controller
@RequiredArgsConstructor
@RequestMapping("/tickets")
public class TicketController {

    private final TicketRepository ticketRepository;
    private final TicketTypeRepository ticketTypeRepository;
    private final StatusRepository statusRepository;
    private final TeamRepository teamRepository;
    private final UserRepository userRepository;
    private final TeamUserRepository teamUserRepository;


    @GetMapping("/new")
    public String showCreateTicketForm(Model model) {
        model.addAttribute("ticketDto", new TicketDto());

        model.addAttribute("ticketTypes", ticketTypeRepository.findAll());
        model.addAttribute("teams", teamRepository.findAll());
        model.addAttribute("users", userRepository.findAll());

        return "tickets-new";
    }

    @PostMapping("/new")
    public String createTicket(@Valid @ModelAttribute("ticketDto") TicketDto ticketDto, BindingResult bindingResult, Model model) {
        
        if (bindingResult.hasErrors()) {
            // Re-inject dropdown options so the form renders correctly with errors
            model.addAttribute("ticketTypes", ticketTypeRepository.findAll());
            model.addAttribute("teams", teamRepository.findAll());
            model.addAttribute("users", userRepository.findAll());
            return "tickets-new";
        }

        Ticket ticket = new Ticket();
        ticket.setTitle(ticketDto.getTitle());
        ticket.setDescription(ticketDto.getDescription());
        ticket.setDueDate(ticketDto.getDueDate());

        ticket.setTicketType(ticketTypeRepository.findById(ticketDto.getTicketTypeId()).orElse(null));
        ticket.setTeam(teamRepository.findById(ticketDto.getTeamId()).orElse(null));
        ticket.setAssignee(userRepository.findById(ticketDto.getAssigneeId()).orElse(null));
        
        if (ticketDto.getReviewerId() != null) {
            ticket.setReviewer(userRepository.findById(ticketDto.getReviewerId()).orElse(null));
        }

                // Set default status to Backlog (ID 0)
        Status backlogStatus = statusRepository.findById((long) 0).orElseThrow(() -> new RuntimeException("Backlog status not found"));
        ticket.setStatus(backlogStatus);

        ticketRepository.save(ticket);

        return "redirect:/tickets/new?success";
    }

    @GetMapping("/{id}")
    public String showTicketDetail(@PathVariable Long id, Model model, Principal principal) {
        Ticket ticket = ticketRepository.findById(id).orElseThrow(() -> new RuntimeException("Ticket not found"));
        User user = userRepository.findByUsername(principal.getName()).orElseThrow();

        boolean isAdmin = teamUserRepository.findByUserAndTeam(user, ticket.getTeam()).map(teamUser -> teamUser.getIsAdmin() == 1).orElse(false);

        model.addAttribute("ticket", ticket);
        model.addAttribute("statuses", statusRepository.findAll());
        model.addAttribute("isAdmin", isAdmin);
        return "ticket-detail";
    }

    @PostMapping("/{id}/update")
    public String updateTicketStatus(@PathVariable Long id, @RequestParam Long statusId) {
        Ticket ticket = ticketRepository.findById(id).orElseThrow(() -> new RuntimeException("Ticket not found"));
        Status status = statusRepository.findById(statusId).orElseThrow(() -> new RuntimeException("Status not found"));

        ticket.setStatus(status);
        ticketRepository.save(ticket);
        return "redirect:/tickets/" + id + "?success";
    }

    @PostMapping("/{id}/delete")
    public String deleteTicket(@PathVariable Long id, Principal principal) {
        Ticket ticket = ticketRepository.findById(id).orElseThrow();
        User user = userRepository.findByUsername(principal.getName()).orElseThrow();

        boolean isAdmin = teamUserRepository.findByUserAndTeam(user, ticket.getTeam()).map(teamUser -> teamUser.getIsAdmin() == 1).orElse(false);

        if (!isAdmin) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN ,"Not an Admin");
        }

        ticketRepository.delete(ticket);
        return "redirect:/tickets?success";
    }
}
