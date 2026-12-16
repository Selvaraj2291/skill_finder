package com.skillfinder.dto;
import com.skillfinder.model.Job;import jakarta.validation.Valid;import jakarta.validation.constraints.NotNull;import jakarta.validation.constraints.Size;import java.time.LocalDate;
public record ApplicationRequest(@NotNull @Valid Job job,@NotNull String status,LocalDate appliedDate,@Size(max=2000) String notes){}