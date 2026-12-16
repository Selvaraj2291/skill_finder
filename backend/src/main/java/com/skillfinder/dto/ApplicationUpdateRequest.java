package com.skillfinder.dto;
import jakarta.validation.constraints.NotBlank;import jakarta.validation.constraints.Size;import java.time.LocalDate;
public record ApplicationUpdateRequest(@NotBlank String status,LocalDate appliedDate,@Size(max=2000) String notes){}