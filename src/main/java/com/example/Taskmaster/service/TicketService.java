package com.example.Taskmaster.service;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import com.example.Taskmaster.dto.TicketFilterDto;
import com.example.Taskmaster.repository.TicketSpecification;
import com.example.Taskmaster.model.Ticket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import com.example.Taskmaster.repository.TicketRepository;

@Service
public class TicketService {


    private final TicketRepository ticketRepository;

    @Autowired
    public TicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    public Page<Ticket> getFilteredTickets(TicketFilterDto ticketFilterDto, Pageable pageable) {
        Specification<Ticket> spec = Specification.where(null);

        if(ticketFilterDto != null) {
            spec = TicketSpecification.filterTickets(ticketFilterDto);
        }

        return ticketRepository.findAll(spec, pageable);
    }


}
