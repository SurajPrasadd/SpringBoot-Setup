package com.sitarabeads.backend.service.bulk;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ImportRow {
    private long rowNumber;
    private String name;
    private String email;
    private String password;
    private String roles;
}
