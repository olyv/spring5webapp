package com.example.transactional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecordService {

    private final JdbcTemplate jdbc;

    public RecordService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 🔄 Unchecked exceptions roll back (count() == 0):
     * By default, Spring only rolls back on RuntimeException and Error.
     * It treats unchecked exceptions as unexpected system failures,
     * so it aborts the transaction and discards the INSERT.
     */
    @Transactional
    public void saveAndThrowUnchecked(String value) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
        throw new RuntimeException("Unchecked failure");
    }

    /**
     * ✅ Checked exceptions commit (count() == 1):
     * Following legacy EJB conventions, Spring treats checked exceptions
     * as recoverable business outcomes rather than fatal errors.
     * When saveAndThrowChecked throws Exception,
     * the proxy commits the INSERT before letting the exception propagate out.
     */
    @Transactional
    public void saveAndThrowChecked(String value) throws Exception {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
        throw new Exception("Checked failure");
    }

    /**
     * 🔄 rollbackFor = Exception.class: Overrides Spring's default rule for checked exceptions,
     * forcing a rollback so service.count() stays 0.
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveAndRollbackOnChecked(String value) throws Exception {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
        throw new Exception("Checked failure with rollback");
    }

    /**
     * ✅ noRollbackFor = IllegalArgumentException.class: Overrides Spring's default rule for unchecked exceptions,
     * allowing the INSERT to commit so service.count() becomes 1.
     */
    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void saveAndCommitOnUnchecked(String value) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
        throw new IllegalArgumentException("Unchecked failure without rollback");
    }

    /**
     * ✅ Private @Transactional methods are ignored (count() == 1):
     * Calls a private @Transactional method within the same bean via `this` (self-invocation).
     * Spring's default proxy-based AOP only intercepts external calls to public methods,
     * so no transaction is started and the INSERT auto-commits before the RuntimeException is thrown.
     */
    public void callPrivateTransactionalMethod(String value) {
        saveAndThrowFromPrivateMethod(value);
    }

    /**
     * 🔄 Self-invocation bypasses Propagation.REQUIRES_NEW (count() == 0):
     * Starts an outer @Transactional context through the proxy, inserts outerValue,
     * and calls saveInNewTransaction via `this`. Because the internal call bypasses the Spring proxy,
     * REQUIRES_NEW is not applied and innerValue runs inside the outer transaction.
     * Throwing RuntimeException rolls back both inserts.
     */
    @Transactional
    public void callRequiresNewMethodAndThrow(String outerValue, String innerValue) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", outerValue);
        saveInNewTransaction(innerValue);
        throw new RuntimeException("Outer transaction fails");
    }

    /**
     * 🔄 propagation = Propagation.REQUIRES_NEW:
     * Suspends any existing transaction and runs in a new, independent transaction
     * when invoked externally through the Spring proxy.
     * When called via self-invocation (e.g., from callRequiresNewMethodAndThrow),
     * the proxy is bypassed and this annotation has no effect.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveInNewTransaction(String value) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
    }

    /**
     * ⚠️ @Transactional has no effect on private methods:
     * Spring AOP proxies cannot intercept private methods (and self-invocation also bypasses the proxy).
     * Each JDBC operation runs without a Spring-managed transaction (auto-commit),
     * so the INSERT is not rolled back when the RuntimeException is thrown.
     */
    @Transactional
    private void saveAndThrowFromPrivateMethod(String value) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", value);
        throw new RuntimeException("Private method failure");
    }

    /**
     * ✅ Self-invocation + caught RuntimeException commits all inserts (count() == 3):
     * Calling saveAndThrowUnchecked via `this` bypasses the Spring proxy, so no inner
     * transaction interceptor runs to mark the transaction rollback-only.
     * Catching the RuntimeException lets the outer proxy commit firstValue, secondValue,
     * and "recovered". (If saveAndThrowUnchecked were on a separate bean with REQUIRED,
     * it would mark the shared transaction rollback-only and trigger UnexpectedRollbackException;
     * isolating it with REQUIRES_NEW or JDBC NESTED savepoints would roll back only secondValue.)
     */
    @Transactional
    public void saveAndCatchUnchecked(String firstValue, String secondValue) {
        jdbc.update("INSERT INTO records(val) VALUES (?)", firstValue);
        try {
            saveAndThrowUnchecked(secondValue);
        } catch (RuntimeException ex) {
            // Swallow exception and continue
        }
        jdbc.update("INSERT INTO records(val) VALUES (?)", "recovered");
    }

    public int count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM records", Integer.class);
    }
}
