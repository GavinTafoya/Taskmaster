package com.example.Taskmaster.controller;
    
import org.springframework.ui.Model;
import org.springframework.data.web.PageableDefault;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;

import com.example.Taskmaster.dto.TicketFilterDto;
import com.example.Taskmaster.repository.StatusRepository;
import com.example.Taskmaster.repository.TeamRepository;
import com.example.Taskmaster.repository.UserRepository;
import com.example.Taskmaster.service.TicketService;
import com.example.Taskmaster.model.Ticket;

import java.security.Principal;

@Controller
public class HomeController {

    private final TicketService ticketService;
    private final TeamRepository teamRepository;
    private final StatusRepository statusRepository;
    private final UserRepository userRepository;

    @Autowired 
    public HomeController(TicketService ticketService, TeamRepository teamRepository, StatusRepository statusRepository, UserRepository userRepository) {
        this.ticketService = ticketService;
        this.teamRepository = teamRepository;
        this.statusRepository = statusRepository;
        this.userRepository = userRepository;
    }
    
    @GetMapping("/")
    public String landingPage(Model model, @ModelAttribute("filterDto") TicketFilterDto filterDto, @PageableDefault(size = 500) Pageable pageable, Principal principal) {
        model.addAttribute("teams", teamRepository.findAll());
        model.addAttribute("statuses", statusRepository.findAll());
        model.addAttribute("users", userRepository.findAll());

        Page<Ticket> ticketPage = ticketService.getFilteredTickets(filterDto, pageable);
        model.addAttribute("ticketPage", ticketPage);

        model.addAttribute("filterDto", filterDto);
        
        return "index";
    }
}
