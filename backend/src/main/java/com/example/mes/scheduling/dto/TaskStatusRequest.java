package com.example.mes.scheduling.dto;

import jakarta.validation.constraints.*;

public record TaskStatusRequest(@NotBlank @Size(max = 20) String status) {}
