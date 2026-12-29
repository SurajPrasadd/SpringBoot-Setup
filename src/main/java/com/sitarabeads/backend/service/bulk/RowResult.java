package com.sitarabeads.backend.service.bulk;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RowResult {
    private long rowNumber;
    private String name;
    private String email;
    private String status;
    private String message;
}
