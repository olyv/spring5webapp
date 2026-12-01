package com.example.beans.scope;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BeanScopeAndCallbacksTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(
                    LifecycleTracker.class,
                    PdfBuffer.class,
                    DirectReportService.class,
                    ReportService.class,
                    SingletonLifecycleBean.class);

    @Test
    void directPrototypeInjectionIntoSingletonReusesSameInstance() {
        contextRunner.run(context -> {
            DirectReportService service = context.getBean(DirectReportService.class);

            UUID first = service.generateReportBufferId();
            UUID second = service.generateReportBufferId();

            assertEquals(first, second);
        });
    }

    @Test
    void objectProviderReturnsFreshPrototypeInstanceOnEachCall() {
        contextRunner.run(context -> {
            ReportService service = context.getBean(ReportService.class);

            PdfBuffer first = service.generateReportBuffer();
            PdfBuffer second = service.generateReportBuffer();

            assertNotSame(first, second);
            assertNotEquals(first.id, second.id);
        });
    }

    @Test
    void singletonBeanIsReusedWhilePrototypeCreatesNewInstancePerLookup() {
        contextRunner.run(context -> {
            SingletonLifecycleBean s1 = context.getBean(SingletonLifecycleBean.class);
            SingletonLifecycleBean s2 = context.getBean(SingletonLifecycleBean.class);
            assertSame(s1, s2);

            PdfBuffer p1 = context.getBean(PdfBuffer.class);
            PdfBuffer p2 = context.getBean(PdfBuffer.class);
            assertNotSame(p1, p2);
        });
    }

    @Test
    void postConstructRunsForBothScopesButPreDestroyRunsOnlyForSingleton() {
        contextRunner.run(context -> {
            LifecycleTracker tracker = context.getBean(LifecycleTracker.class);
            ReportService reportService = context.getBean(ReportService.class);

            // 1 PdfBuffer was created for DirectReportService + 1 SingletonLifecycleBean at startup;
            // creating 2 more via ObjectProvider should invoke @PostConstruct 2 more times.
            reportService.generateReportBuffer();
            reportService.generateReportBuffer();

            long pdfInits = tracker.initialized.stream().filter("PdfBuffer"::equals).count();
            long singletonInits = tracker.initialized.stream().filter("SingletonLifecycleBean"::equals).count();
            assertEquals(3, pdfInits);
            assertEquals(1, singletonInits);

            context.close();

            assertEquals(List.of("SingletonLifecycleBean"), tracker.destroyed);
            assertFalse(tracker.destroyed.contains("PdfBuffer"));
        });
    }
}
