package com.example.Taskmaster.repository;
import com.example.Taskmaster.dto.TicketFilterDto;
import org.springframework.data.jpa.domain.Specification;
import com.example.Taskmaster.model.Ticket;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;

public class TicketSpecification {
    public static Specification<Ticket> filterTickets(TicketFilterDto filter) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter.getTextSearch() != null && !filter.getTextSearch().isEmpty()) {
                String pattern = "%" + filter.getTextSearch().toLowerCase() + "%";
                predicates.add(criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("title")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(root.get("description")), pattern)
                ));
            }

            if (filter.getTeamId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("team").get("id"), filter.getTeamId()));
            }

            if (filter.getStatusIds() != null && !filter.getStatusIds().isEmpty()) {
                predicates.add(root.get("status").get("id").in(filter.getStatusIds()));
            }

            if (filter.getAssigneeId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("assignee").get("id"), filter.getAssigneeId()));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }
}