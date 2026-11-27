package com.example.services;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RecordServiceTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RecordService service;

    @Autowired
    TransactionTemplate transactionTemplate;

    @BeforeEach
    void resetTable() {
        jdbc.execute("DROP TABLE IF EXISTS records");
        jdbc.execute("CREATE TABLE records(val VARCHAR(50))");
    }

    @Test
    void testUncheckedException() {
        assertThrows(RuntimeException.class, () -> service.saveAndThrowUnchecked("A"));
        System.out.println("Count after unchecked: " + service.count());
    }

    @Test
    void testCheckedException() {
        assertThrows(Exception.class, () -> service.saveAndThrowChecked("B"));
        System.out.println("Count after checked: " + service.count());
    }

    @Test
    void testRollbackForCheckedException() {
        assertThrows(Exception.class, () -> service.saveAndRollbackOnChecked("C"));
        assertEquals(0, service.count());
    }

    @Test
    void testNoRollbackForUncheckedException() {
        assertThrows(IllegalArgumentException.class, () -> service.saveAndCommitOnUnchecked("D"));
        assertEquals(1, service.count());
    }

    @Test
    void testTransactionalAnnotationOnPrivateMethodIsNotApplied() {
        assertThrows(RuntimeException.class, () -> service.callPrivateTransactionalMethod("E"));
        assertEquals(1, service.count());
    }

    @Test
    void testSelfInvocationDoesNotApplyRequiresNewPropagation() {
        assertThrows(RuntimeException.class,
                () -> service.callRequiresNewMethodAndThrow("outer", "inner"));
        assertEquals(0, service.count());
    }

    @Test
    void testSaveAndCatchUncheckedCommitsAllInserts() {
        assertDoesNotThrow(() -> service.saveAndCatchUnchecked("A", "B"));

        assertEquals(3, service.count());
        List<String> values = jdbc.queryForList("SELECT val FROM records", String.class);
        assertEquals(List.of("A", "B", "recovered"), values);
    }

    @Test
    void testSaveInNewTransactionCommitsIndependentlyWhenCalledThroughProxy() {
        transactionTemplate.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO records(val) VALUES (?)", "outer");
            service.saveInNewTransaction("inner");
            status.setRollbackOnly();
        });

        assertEquals(1, service.count());
        List<String> values = jdbc.queryForList("SELECT val FROM records", String.class);
        assertEquals(List.of("inner"), values);
    }
}