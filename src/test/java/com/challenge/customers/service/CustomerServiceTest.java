package com.challenge.customers.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.challenge.customers.dto.request.CustomerCreateRequest;
import com.challenge.customers.dto.request.CustomerUpdateRequest;
import com.challenge.customers.dto.response.CustomerResponse;
import com.challenge.customers.entity.Customer;
import com.challenge.customers.exception.CountryProviderException;
import com.challenge.customers.exception.CountryProviderException.FailureType;
import com.challenge.customers.exception.CustomerNotFoundException;
import com.challenge.customers.exception.DuplicateEmailException;
import com.challenge.customers.exception.InvalidCountryException;
import com.challenge.customers.exception.InvalidCountryFilterException;
import com.challenge.customers.repository.CustomerRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    CustomerRepository repository;

    @Mock
    CountryDemonymService countryDemonymService;

    CustomerService service;

    @BeforeEach
    void setUp() {
        service = new CustomerService(repository, countryDemonymService);
    }

    private static CustomerCreateRequest validCreateRequest() {
        return new CustomerCreateRequest("Laura", "Sofía", "Gómez", "Pérez",
                "Laura.Gomez@Example.com", "Calle Mayor 12", "+34 612 345 678", "es");
    }

    private static Customer customerMock() {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(7L);
        when(customer.getFirstName()).thenReturn("Laura");
        when(customer.getSecondName()).thenReturn("Sofía");
        when(customer.getFirstLastName()).thenReturn("Gómez");
        when(customer.getSecondLastName()).thenReturn("Pérez");
        when(customer.getEmail()).thenReturn("laura.gomez@example.com");
        when(customer.getAddress()).thenReturn("Calle Mayor 12");
        when(customer.getPhone()).thenReturn("+34 612 345 678");
        when(customer.getCountry()).thenReturn("ES");
        when(customer.getDemonym()).thenReturn("español");
        return customer;
    }

    @Test
    void createResolvesDemonymAndPersistsNormalizedCustomer() {
        CustomerCreateRequest request = validCreateRequest();
        Customer persisted = customerMock();
        when(countryDemonymService.findDemonym("ES")).thenReturn("español");
        when(repository.create(any(Customer.class))).thenReturn(persisted);

        CustomerResponse response = service.create(request);

        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(repository).create(captor.capture());
        Customer saved = captor.getValue();
        assertEquals("Laura", saved.getFirstName());
        assertEquals("Sofía", saved.getSecondName());
        assertEquals("Gómez", saved.getFirstLastName());
        assertEquals("Pérez", saved.getSecondLastName());
        assertEquals("laura.gomez@example.com", saved.getEmail());
        assertEquals("Calle Mayor 12", saved.getAddress());
        assertEquals("+34 612 345 678", saved.getPhone());
        assertEquals("ES", saved.getCountry());
        assertEquals("español", saved.getDemonym());
        assertEquals(7L, response.id());
        assertEquals("español", response.demonym());
        verify(countryDemonymService).findDemonym("ES");
    }

    @Test
    void createDoesNotPersistWhenProviderFails() {
        CustomerCreateRequest request = validCreateRequest();
        when(countryDemonymService.findDemonym("ES")).thenThrow(new CountryProviderException(
                FailureType.SERVER_ERROR, "ES", 500, true, "provider failure"));

        assertThrows(CountryProviderException.class, () -> service.create(request));
        verify(repository).existsByEmail("laura.gomez@example.com");
        verify(repository, never()).create(any());
    }

    @Test
    void createDoesNotPersistWhenCountryDoesNotExist() {
        CustomerCreateRequest request = validCreateRequest();
        when(countryDemonymService.findDemonym("ES")).thenThrow(new InvalidCountryException("ES"));

        assertThrows(InvalidCountryException.class, () -> service.create(request));
        verify(repository).existsByEmail("laura.gomez@example.com");
        verify(repository, never()).create(any());
    }

    @Test
    void createRejectsExistingEmailWithoutCallingCountryProvider() {
        CustomerCreateRequest request = validCreateRequest();
        when(repository.existsByEmail("laura.gomez@example.com")).thenReturn(true);

        assertThrows(DuplicateEmailException.class, () -> service.create(request));
        verify(countryDemonymService, never()).findDemonym(anyString());
        verify(repository, never()).create(any());
    }

    @Test
    void createPropagatesDuplicateEmailFromRepository() {
        CustomerCreateRequest request = validCreateRequest();
        when(countryDemonymService.findDemonym("ES")).thenReturn("español");
        when(repository.create(any(Customer.class))).thenThrow(new DuplicateEmailException());

        assertThrows(DuplicateEmailException.class, () -> service.create(request));
    }

    @Test
    void updateOnlyEmailDoesNotCallCountryProviderAndPreservesOtherFields() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("  NEW.Email@Example.com ");
        Customer persisted = customerMock();
        when(repository.update(7L, request, null)).thenReturn(persisted);

        CustomerResponse response = service.update(7L, request);

        assertEquals("new.email@example.com", request.getEmail());
        assertEquals(7L, response.id());
        verify(countryDemonymService, never()).findDemonym(anyString());
        verify(repository).update(7L, request, null);
    }

    @Test
    void updateOnlyAddressDoesNotCallCountryProvider() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setAddress("  Nueva dirección 45  ");
        Customer persisted = customerMock();
        when(repository.update(7L, request, null)).thenReturn(persisted);

        service.update(7L, request);

        assertEquals("Nueva dirección 45", request.getAddress());
        verify(countryDemonymService, never()).findDemonym(anyString());
        verify(repository).update(7L, request, null);
    }

    @Test
    void updateOnlyPhoneDoesNotCallCountryProvider() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setPhone(" +1 809 555 0100 ");
        Customer persisted = customerMock();
        when(repository.update(7L, request, null)).thenReturn(persisted);

        service.update(7L, request);

        assertEquals("+1 809 555 0100", request.getPhone());
        verify(countryDemonymService, never()).findDemonym(anyString());
    }

    @Test
    void updateCountryResolvesDemonymAndPassesItToRepository() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setCountry(" do ");
        when(countryDemonymService.findDemonym("DO")).thenReturn("dominicano");
        Customer persisted = customerMock();
        when(repository.update(7L, request, "dominicano")).thenReturn(persisted);

        service.update(7L, request);

        assertEquals("DO", request.getCountry());
        verify(countryDemonymService).findDemonym("DO");
        verify(repository).update(7L, request, "dominicano");
    }

    @Test
    void updateCountryDoesNotPersistAnyChangeWhenProviderFails() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("changed@example.com");
        request.setCountry("DO");
        when(countryDemonymService.findDemonym("DO")).thenThrow(new CountryProviderException(
                FailureType.SERVER_ERROR, "DO", 503, true, "provider failure"));

        assertThrows(CountryProviderException.class, () -> service.update(7L, request));
        verify(repository, never()).update(any(), any(), any());
    }

    @Test
    void updatePropagatesCustomerNotFound() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setPhone("+1 809 555 0100");
        when(repository.update(7L, request, null)).thenThrow(new CustomerNotFoundException());

        assertThrows(CustomerNotFoundException.class, () -> service.update(7L, request));
        verify(countryDemonymService, never()).findDemonym(anyString());
    }

    @Test
    void updatePropagatesDuplicateEmailFromRepository() {
        CustomerUpdateRequest request = new CustomerUpdateRequest();
        request.setEmail("taken@example.com");
        when(repository.update(7L, request, null)).thenThrow(new DuplicateEmailException());

        assertThrows(DuplicateEmailException.class, () -> service.update(7L, request));
    }

    @Test
    void findByIdReturnsMappedCustomer() {
        Customer customer = customerMock();
        when(repository.findById(7L)).thenReturn(customer);

        CustomerResponse response = service.findById(7L);

        assertEquals(7L, response.id());
        assertEquals("laura.gomez@example.com", response.email());
        assertEquals("ES", response.country());
        assertEquals("español", response.demonym());
    }

    @Test
    void findByIdThrowsWhenCustomerDoesNotExist() {
        when(repository.findById(99L)).thenReturn(null);

        assertThrows(CustomerNotFoundException.class, () -> service.findById(99L));
    }

    @Test
    void findAllWithoutFilterReturnsAllCustomersOrdered() {
        Customer first = customerMock();
        Customer second = customerMock();
        when(repository.findAllOrdered()).thenReturn(List.of(first, second));

        List<CustomerResponse> response = service.findAll(null);

        assertEquals(2, response.size());
        verify(repository).findAllOrdered();
        verify(repository, never()).findByCountryOrdered(anyString());
    }

    @Test
    void findAllReturnsEmptyListWhenThereAreNoCustomers() {
        when(repository.findAllOrdered()).thenReturn(List.of());

        assertTrue(service.findAll(null).isEmpty());
    }

    @Test
    void findAllNormalizesCountryFilterBeforeQuerying() {
        Customer customer = customerMock();
        when(repository.findByCountryOrdered("ES")).thenReturn(List.of(customer));

        List<CustomerResponse> response = service.findAll(" es ");

        assertEquals(1, response.size());
        verify(repository).findByCountryOrdered("ES");
        verify(repository, never()).findAllOrdered();
    }

    @Test
    void findAllReturnsEmptyListWhenCountryFilterHasNoMatches() {
        when(repository.findByCountryOrdered("ZZ")).thenReturn(List.of());

        assertTrue(service.findAll("zz").isEmpty());
        verify(repository).findByCountryOrdered("ZZ");
    }

    @Test
    void findAllRejectsBlankCountryFilter() {
        assertThrows(InvalidCountryFilterException.class, () -> service.findAll("   "));
        verify(repository, never()).findByCountryOrdered(anyString());
        verify(repository, never()).findAllOrdered();
    }

    @Test
    void findAllRejectsOneLetterCountryFilter() {
        assertThrows(InvalidCountryFilterException.class, () -> service.findAll("E"));
        verifyNoInteractions(repository);
    }

    @Test
    void findAllRejectsThreeLetterCountryFilter() {
        assertThrows(InvalidCountryFilterException.class, () -> service.findAll("ESP"));
        verifyNoInteractions(repository);
    }

    @Test
    void findAllRejectsNonAlphabeticCountryFilter() {
        assertThrows(InvalidCountryFilterException.class, () -> service.findAll("E1"));
        verifyNoInteractions(repository);
    }

    @Test
    void findAllRejectsEmptyCountryFilter() {
        assertThrows(InvalidCountryFilterException.class, () -> service.findAll(""));
        verifyNoInteractions(repository);
    }

    @Test
    void deleteDelegatesToRepository() {
        service.delete(7L);
        verify(repository).delete(7L);
    }

    @Test
    void deletePropagatesCustomerNotFound() {
        org.mockito.Mockito.doThrow(new CustomerNotFoundException()).when(repository).delete(99L);

        assertThrows(CustomerNotFoundException.class, () -> service.delete(99L));
    }
}
