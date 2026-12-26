package com.challenge.customers.repository;

import com.challenge.customers.dto.request.CustomerUpdateRequest;
import com.challenge.customers.entity.Customer;
import com.challenge.customers.exception.CustomerNotFoundException;
import com.challenge.customers.exception.DataIntegrityException;
import com.challenge.customers.exception.DuplicateEmailException;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import java.sql.SQLException;
import java.util.List;

@ApplicationScoped
public class CustomerRepository implements PanacheRepositoryBase<Customer, Long> {

    private static final String EMAIL_UNIQUE_CONSTRAINT = "uk_customers_email";

    public List<Customer> findAllOrdered() {
        return find("order by id").list();
    }

    public List<Customer> findByCountryOrdered(String country) {
        return find("country = ?1 order by id", country).list();
    }

    public boolean existsByEmail(String email) {
        return count("email = ?1", email) > 0;
    }

    /**
     * Persists a customer. Email uniqueness is checked here and also enforced by
     * the database constraint so concurrent requests cannot create duplicates.
     */
    @Transactional
    public Customer create(Customer customer) {
        if (count("email = ?1", customer.getEmail()) > 0) {
            throw new DuplicateEmailException();
        }
        try {
            persistAndFlush(customer);
            return customer;
        } catch (PersistenceException exception) {
            throw translateIntegrityFailure(exception);
        }
    }

    /**
     * Applies a validated partial update inside a single transaction. The caller
     * resolves the demonym before invoking this method, so no database transaction
     * is open while the external HTTP call is in progress.
     */
    @Transactional
    public Customer update(Long id, CustomerUpdateRequest request, String newDemonym) {
        Customer customer = findById(id);
        if (customer == null) {
            throw new CustomerNotFoundException();
        }
        if (request.hasEmail()) {
            if (count("email = ?1 and id <> ?2", request.getEmail(), id) > 0) {
                throw new DuplicateEmailException();
            }
            customer.changeEmail(request.getEmail());
        }
        if (request.hasAddress()) {
            customer.changeAddress(request.getAddress());
        }
        if (request.hasPhone()) {
            customer.changePhone(request.getPhone());
        }
        if (request.hasCountry()) {
            customer.changeCountry(request.getCountry(), newDemonym);
        }
        try {
            flush();
            return customer;
        } catch (PersistenceException exception) {
            throw translateIntegrityFailure(exception);
        }
    }

    @Transactional
    public void delete(Long id) {
        Customer customer = findById(id);
        if (customer == null) {
            throw new CustomerNotFoundException();
        }
        delete(customer);
    }

    private RuntimeException translateIntegrityFailure(PersistenceException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException) {
                String sqlState = sqlException.getSQLState();
                if (sqlState != null && sqlState.startsWith("23")) {
                    if ("23505".equals(sqlState) && containsConstraint(sqlException, EMAIL_UNIQUE_CONSTRAINT)) {
                        return new DuplicateEmailException();
                    }
                    return new DataIntegrityException(exception);
                }
            }
        }
        return exception;
    }

    private boolean containsConstraint(Throwable throwable, String constraint) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().contains(constraint)) {
                return true;
            }
        }
        return false;
    }
}
