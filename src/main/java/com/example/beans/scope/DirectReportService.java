package com.example.beans.scope;

import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * ⚠️ Trap: Injecting a prototype bean directly into a singleton constructor.
 * Spring resolves PdfBuffer once when DirectReportService is instantiated,
 * so every call reuses the exact same PdfBuffer instance.
 */
@Service
public class DirectReportService {

    private final PdfBuffer buffer;

    public DirectReportService(PdfBuffer buffer) {
        this.buffer = buffer;
    }

    public UUID generateReportBufferId() {
        return buffer.id;
    }
}
