package io.github.viveksadhu9725.helpdesk.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Generic status message returned by authentication endpoints. */
public record MessageResponse(@Schema(example = "Password has been reset successfully.") String message) {
}
