package com.example.Taskmaster.dto;

import java.util.List;
import lombok.Data;

@Data
public class TicketFilterDto {
    private String textSearch;
    private Long teamId;
    private List<Integer> statusIds;
    private Long assigneeId;
}
