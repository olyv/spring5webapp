package com.example.beans.scope;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * ✅ Solution: Injecting ObjectProvider<PdfBuffer> into a singleton.
 * Calling getObject() queries the ApplicationContext at runtime and returns
 * a brand-new prototype PdfBuffer on every call.
 */
@Service
public class ReportService {

    private final ObjectProvider<PdfBuffer> bufferProvider;

    public ReportService(ObjectProvider<PdfBuffer> bufferProvider) {
        this.bufferProvider = bufferProvider;
    }

    public PdfBuffer generateReportBuffer() {
        return bufferProvider.getObject();
    }
}
