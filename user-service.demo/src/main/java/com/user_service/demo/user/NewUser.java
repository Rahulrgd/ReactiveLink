package com.user_service.demo.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record NewUser(@NotBlank String firstName, @NotBlank String lastName, @NotNull @Min(1) @Max(150) Integer age) {
}
