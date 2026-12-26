package com.challenge.customers.service;

import com.challenge.customers.dto.request.CustomerCreateRequest;
import com.challenge.customers.dto.request.CustomerUpdateRequest;
import com.challenge.customers.dto.response.CustomerResponse;
import com.challenge.customers.entity.Customer;
import com.challenge.customers.exception.CustomerNotFoundException;
import com.challenge.customers.exception.DuplicateEmailException;
import com.challenge.customers.exception.InvalidCountryFilterException;
import com.challenge.customers.mapper.CustomerMapper;
import com.challenge.customers.repository.CustomerRepository;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@ApplicationScoped
public class CustomerService {

    private static final Pattern COUNTRY_FILTER = Pattern.compile("^[A-Z]{2}$");

    private final CustomerRepository customerRepository;
    private final CountryDemonymService countryDemonymService;

    public CustomerService(CustomerRepository customerRepository, CountryDemonymService countryDemonymService) {
        this.customerRepository = customerRepository;
        this.countryDemonymService = countryDemonymService;
    }

    public CustomerResponse create(CustomerCreateRequest request) {
        // Known duplicates are rejected before spending a Countries API request.
        // The repository and the database unique constraint still guard races.
        if (customerRepository.existsByEmail(request.email())) {
            throw new DuplicateEmailException();
        }
        // External lookup happens before the transactional persistence call.
        String demonym = countryDemonymService.findDemonym(request.country());
        Customer customer = CustomerMapper.toEntity(request, demonym);
        return CustomerMapper.toResponse(customerRepository.create(customer));
    }

    public List<CustomerResponse> findAll(String countryFilter) {
        List<Customer> customers;
        if (countryFilter == null) {
            customers = customerRepository.findAllOrdered();
        } else {
            String normalizedCountry = normalizeCountryFilter(countryFilter);
            customers = customerRepository.findByCountryOrdered(normalizedCountry);
        }
        return customers.stream().map(CustomerMapper::toResponse).toList();
    }

    public CustomerResponse findById(Long id) {
        Customer customer = customerRepository.findById(id);
        if (customer == null) {
            throw new CustomerNotFoundException();
        }
        return CustomerMapper.toResponse(customer);
    }

    public CustomerResponse update(Long id, CustomerUpdateRequest request) {
        // Resolve the demonym outside any database transaction; if the provider fails,
        // no changes are applied to the customer.
        String newDemonym = request.hasCountry()
                ? countryDemonymService.findDemonym(request.getCountry())
                : null;
        Customer updated = customerRepository.update(id, request, newDemonym);
        return CustomerMapper.toResponse(updated);
    }

    public void delete(Long id) {
        customerRepository.delete(id);
    }

    private String normalizeCountryFilter(String countryFilter) {
        String normalized = countryFilter.strip().toUpperCase(Locale.ROOT);
        if (!COUNTRY_FILTER.matcher(normalized).matches()) {
            throw new InvalidCountryFilterException();
        }
        return normalized;
    }
}
