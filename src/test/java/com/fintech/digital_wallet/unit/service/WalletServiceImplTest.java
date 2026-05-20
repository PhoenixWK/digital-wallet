package com.fintech.digital_wallet.unit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.fintech.digital_wallet.domain.entity.account.Account;
import com.fintech.digital_wallet.domain.entity.transaction.Transaction;
import com.fintech.digital_wallet.domain.enums.TransactionStatus;
import com.fintech.digital_wallet.domain.enums.TransactionType;
import com.fintech.digital_wallet.dto.TransactionDTO;
import com.fintech.digital_wallet.dto.request.CreateAccountRequest;
import com.fintech.digital_wallet.dto.request.WithdrawRequest;
import com.fintech.digital_wallet.dto.response.AccountResponse;
import com.fintech.digital_wallet.dto.response.TransactionResponse;
import com.fintech.digital_wallet.exception.AppException;
import com.fintech.digital_wallet.repository.AccountRepository;
import com.fintech.digital_wallet.repository.TransactionRepository;
import com.fintech.digital_wallet.service.impl.WalletServiceImpl;

@ExtendWith(MockitoExtension.class)
@DisplayName("WalletServiceImpl Unit Tests")
public class WalletServiceImplTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private WalletServiceImpl walletService;

    private Account sampleAccount;

    @BeforeEach
    void setup() {
        sampleAccount = Account.builder()
            .id(1L)
            .ownerName("John Doe")
            .accountNumber("VW-000001")
            .balance(BigDecimal.ZERO)
            .createdAt(LocalDateTime.of(2026, 5, 10, 12, 0))
            .build();
    }

    @Nested
    @DisplayName("Tests for createAccount()")
    class CreateAccountTests {

        // -------------------------------------------------------------------------
        // Happy Path: service returns a fully mapped AccountResponse from the saved
        // entity. All fields must be present and match what the repository returned.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should return AccountResponse with all fields mapped from saved entity")
        void createAccount_withValidOwnerName_shouldReturnAccountResponse() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("John Doe");

            Account savedAccount = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber("VW-000001")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.of(2026, 5, 10, 12, 0))
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            AccountResponse response = walletService.createAccount(request);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(1L);
            assertThat(response.getOwnerName()).isEqualTo("John Doe");
            assertThat(response.getAccountNumber()).isEqualTo("VW-000001");
            assertThat(response.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(response.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 5, 10, 12, 0));
        }

        // -------------------------------------------------------------------------
        // Verify the Account entity passed to save() carries only the ownerName
        // set by the service — balance, accountNumber, etc. are NOT pre-set by the
        // service layer (they are handled by JPA @PrePersist).
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should persist Account with only ownerName set before save")
        void createAccount_shouldPersistAccountWithCorrectOwnerName() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Jane Smith");

            Account savedAccount = Account.builder()
                    .id(2L)
                    .ownerName("Jane Smith")
                    .accountNumber("VW-000002")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            ArgumentCaptor<Account> captor = ArgumentCaptor.forClass(Account.class);

            // Act
            walletService.createAccount(request);

            // Assert: capture the account passed into save() and inspect it
            verify(accountRepository).save(captor.capture());
            Account captured = captor.getValue();

            assertThat(captured.getOwnerName()).isEqualTo("Jane Smith");
            // Service must NOT manually assign balance or accountNumber — those belong
            // to the JPA lifecycle (@PrePersist) and integration layer.
            assertThat(captured.getBalance()).isNull();
            assertThat(captured.getAccountNumber()).isNull();
        }

        // -------------------------------------------------------------------------
        // The default balance of a new account must always be zero, ensuring no
        // money is credited or debited on account creation by the service itself.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should return zero balance for newly created account")
        void createAccount_shouldReturnZeroBalance() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Alice");

            Account savedAccount = Account.builder()
                    .id(3L)
                    .ownerName("Alice")
                    .accountNumber("VW-000003")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            AccountResponse response = walletService.createAccount(request);

            // Assert
            assertThat(response.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        // -------------------------------------------------------------------------
        // The service must delegate persistence to the repository exactly once.
        // Calling save() more or fewer times indicates a logic bug.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should call accountRepository.save() exactly once")
        void createAccount_shouldCallRepositorySaveExactlyOnce() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Bob");

            Account savedAccount = Account.builder()
                    .id(4L)
                    .ownerName("Bob")
                    .accountNumber("VW-000004")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            walletService.createAccount(request);

            // Assert
            verify(accountRepository, times(1)).save(any(Account.class));
        }

        // -------------------------------------------------------------------------
        // Every field returned by the repository must be mapped into the response —
        // no field should be silently dropped or mixed up during mapping.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should map all fields from saved entity to AccountResponse")
        void createAccount_shouldMapAllFieldsFromSavedEntity() {
            // Arrange
            LocalDateTime now = LocalDateTime.of(2026, 5, 10, 9, 30);
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Charlie");

            Account savedAccount = Account.builder()
                    .id(99L)
                    .ownerName("Charlie")
                    .accountNumber("VW-000099")
                    .balance(BigDecimal.ZERO)
                    .createdAt(now)
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            AccountResponse response = walletService.createAccount(request);

            // Assert: each field is individually verified to catch any mapping swap
            assertThat(response.getId()).isEqualTo(99L);
            assertThat(response.getOwnerName()).isEqualTo("Charlie");
            assertThat(response.getAccountNumber()).isEqualTo("VW-000099");
            assertThat(response.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(response.getCreatedAt()).isEqualTo(now);
        }

        // -------------------------------------------------------------------------
        // If the repository throws (e.g. DB constraint violation, connection error),
        // the service must NOT swallow the exception — it should propagate to the
        // caller so the transaction is rolled back and the error is surfaced.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should propagate exception when repository throws")
        void createAccount_whenRepositoryThrowsException_shouldPropagateException() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Dave");

            when(accountRepository.save(any(Account.class)))
                    .thenThrow(new RuntimeException("DB connection failed"));

            // Act & Assert
            assertThatThrownBy(() -> walletService.createAccount(request))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("DB connection failed");
        }

        // -------------------------------------------------------------------------
        // Boundary: ownerName at its minimum allowed length (2 chars).
        // The service should handle short names without error.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should succeed when ownerName is at minimum length (2 chars)")
        void createAccount_withOwnerNameAtMinLength_shouldSucceed() {
            // Arrange
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName("Jo"); // exactly 2 characters

            Account savedAccount = Account.builder()
                    .id(5L)
                    .ownerName("Jo")
                    .accountNumber("VW-000005")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            AccountResponse response = walletService.createAccount(request);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.getOwnerName()).isEqualTo("Jo");
        }

        // -------------------------------------------------------------------------
        // Boundary: ownerName at its maximum allowed length (100 chars).
        // The service should handle long names without truncation or error.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should succeed when ownerName is at maximum length (100 chars)")
        void createAccount_withOwnerNameAtMaxLength_shouldSucceed() {
            // Arrange
            String maxName = "A".repeat(100); // exactly 100 characters
            CreateAccountRequest request = new CreateAccountRequest();
            request.setOwnerName(maxName);

            Account savedAccount = Account.builder()
                    .id(6L)
                    .ownerName(maxName)
                    .accountNumber("VW-000006")
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);

            // Act
            AccountResponse response = walletService.createAccount(request);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.getOwnerName()).hasSize(100);
        }
    }

    @Nested
    @DisplayName("Tests for getAccountByAccountNumber()")
    class GetAccountByAccountNumberTests {
        // Tests for getAccountByAccountNumber() would go here, following a similar
        // pattern of arranging mock data, invoking the service method, and asserting
        // the response and interactions with the repository.

        @Test
        @DisplayName("Should return AccountResponse when account number exists")
        void getAccountByAccountNumber_withValidAccountNumber_shouldReturnAccountResponse() {
            //Arrange
            String accountNumber = "VW-000001";
            when(accountRepository.findByAccountNumber(accountNumber)).thenReturn(Optional.of(sampleAccount));

            //Act
            AccountResponse response = walletService.getAccountByAccountNumber(accountNumber);

            //Assert
            verify(accountRepository, times(1)).findByAccountNumber(accountNumber);
            assertThat(response).isNotNull();
            assertThat(response.getAccountNumber()).isEqualTo(accountNumber);
        }

        @Test
        @DisplayName("Should throw AppException when account number does not exist")
        void getAccountByAccountNumber_withNonExistentAccountNumber_shouldThrowAppException() {
            //Arrange
            String accountNumber = "VW-999999";
            when(accountRepository.findByAccountNumber(accountNumber)).thenReturn(Optional.empty());

            //Act & Assert
            assertThatThrownBy(() -> walletService.getAccountByAccountNumber(accountNumber))
                    .isInstanceOf(AppException.class)
                    .hasMessageContaining("Account not found")
                    .extracting("httpStatus").isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("Tests for withdraw()")
    class WithdrawTests {

        // -------------------------------------------------------------------------
        // AC-04-01: Valid withdrawal with sufficient balance.
        // Service must subtract the amount from the balance, save the account,
        // save a WITHDRAWAL transaction, and return HTTP 200 with SUCCESS status.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-01: Should subtract amount and return SUCCESS when balance is sufficient")
        void withdraw_sufficientBalance_shouldReturnSuccess() {
            // Arrange
            String accountNumber = "VW-000001";
            BigDecimal initialBalance = new BigDecimal("500000");
            BigDecimal withdrawAmount = new BigDecimal("200000");
            BigDecimal expectedBalance = new BigDecimal("300000");

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(initialBalance)
                    .createdAt(LocalDateTime.now())
                    .build();

            Account savedAccount = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(expectedBalance)
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(withdrawAmount)
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            TransactionResponse<TransactionDTO> response = walletService.withdraw(request);

            // Assert
            assertThat(response).isNotNull();
            assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
            assertThat(response.getData()).isNotNull();
            assertThat(response.getData().getType()).isEqualTo(TransactionType.WITHDRAWAL);
            assertThat(response.getData().getStatus()).isEqualTo(TransactionStatus.SUCCESS);
            assertThat(response.getData().getAmount()).isEqualByComparingTo(withdrawAmount);

            // Verify balance was correctly subtracted
            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());
            assertThat(accountCaptor.getValue().getBalance()).isEqualByComparingTo(expectedBalance);

            verify(transactionRepository, times(1)).save(any(Transaction.class));
        }

        // -------------------------------------------------------------------------
        // AC-04-02: Withdraw exactly the full balance.
        // Edge case — balance should become exactly 0, not negative.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-02: Should reduce balance to zero when withdrawing exact balance")
        void withdraw_exactBalanceAmount_shouldReturnSuccessWithZeroBalance() {
            // Arrange
            String accountNumber = "VW-000001";
            BigDecimal balance = new BigDecimal("500000");

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(balance)
                    .createdAt(LocalDateTime.now())
                    .build();

            Account savedAccount = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(balance) // withdraw exactly 500,000
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenReturn(savedAccount);
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            TransactionResponse<TransactionDTO> response = walletService.withdraw(request);

            // Assert
            assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);

            ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
            verify(accountRepository).save(accountCaptor.capture());
            assertThat(accountCaptor.getValue().getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        }

        // -------------------------------------------------------------------------
        // AC-04-03: Withdraw exceeds balance.
        // Service must throw AppException 400 with "So tien khong du de rut" and
        // must NOT save anything — no account save, no transaction save.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-03: Should throw AppException 400 when withdraw amount exceeds balance")
        void withdraw_exceedingBalance_shouldThrowAppException() {
            // Arrange
            String accountNumber = "VW-000001";

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(new BigDecimal("500000"))
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(new BigDecimal("600000"))
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));

            // Act & Assert
            assertThatThrownBy(() -> walletService.withdraw(request))
                    .isInstanceOf(AppException.class)
                    .extracting("httpStatus").isEqualTo(HttpStatus.BAD_REQUEST);

            verify(accountRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        // -------------------------------------------------------------------------
        // AC-04-04: Balance is 0, any withdrawal must fail.
        // The minimum valid withdrawal is 1,000, but balance = 0 means it is
        // always insufficient regardless of amount.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-04: Should throw AppException 400 when account balance is zero")
        void withdraw_zeroBalance_shouldThrowAppException() {
            // Arrange
            String accountNumber = "VW-000001";

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(BigDecimal.ZERO)
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(new BigDecimal("1000"))
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));

            // Act & Assert
            assertThatThrownBy(() -> walletService.withdraw(request))
                    .isInstanceOf(AppException.class)
                    .extracting("httpStatus").isEqualTo(HttpStatus.BAD_REQUEST);

            verify(accountRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        // -------------------------------------------------------------------------
        // AC-04-05: amount < 1000 (minimum threshold).
        // Validation must fire BEFORE any DB call — the lock query must never execute.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-05: Should throw AppException 400 and skip DB when amount is below minimum")
        void withdraw_amountBelowMinimum_shouldThrowBeforeAnyRepositoryCall() {
            // Arrange
            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber("VW-000001")
                    .amount(new BigDecimal("500"))
                    .build();

            // Act & Assert
            assertThatThrownBy(() -> walletService.withdraw(request))
                    .isInstanceOf(AppException.class)
                    .hasMessageContaining("So tien toi thieu la 1,000d")
                    .extracting("httpStatus").isEqualTo(HttpStatus.BAD_REQUEST);

            // Validation must short-circuit before touching the DB
            verify(accountRepository, never()).findByAccountNumberWithLock(any());
            verify(accountRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        // -------------------------------------------------------------------------
        // AC-04-05 (boundary): amount = exactly 1000 must pass validation.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("AC-04-05 boundary: Should accept amount equal to minimum threshold (1000)")
        void withdraw_amountAtMinimumThreshold_shouldPassValidation() {
            // Arrange
            String accountNumber = "VW-000001";

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(new BigDecimal("500000"))
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(new BigDecimal("1000"))
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act & Assert — should NOT throw
            TransactionResponse<TransactionDTO> response = walletService.withdraw(request);
            assertThat(response.getStatus()).isEqualTo(HttpStatus.OK);
        }

        // -------------------------------------------------------------------------
        // Account not found — service must throw AppException 404 and persist nothing.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should throw AppException 404 when account number does not exist")
        void withdraw_accountNotFound_shouldThrowAppException404() {
            // Arrange
            String accountNumber = "VW-999999";

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(new BigDecimal("50000"))
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.empty());

            // Act & Assert
            assertThatThrownBy(() -> walletService.withdraw(request))
                    .isInstanceOf(AppException.class)
                    .extracting("httpStatus").isEqualTo(HttpStatus.NOT_FOUND);

            verify(accountRepository, never()).save(any());
            verify(transactionRepository, never()).save(any());
        }

        // -------------------------------------------------------------------------
        // Verify the Transaction saved to the repository has the correct fields:
        // sourceAccount = the debited account, targetAccount = null, type = WITHDRAWAL.
        // -------------------------------------------------------------------------
        @Test
        @DisplayName("Should save Transaction with correct source, null target, and WITHDRAWAL type")
        void withdraw_shouldSaveTransactionWithCorrectFields() {
            // Arrange
            String accountNumber = "VW-000001";
            BigDecimal amount = new BigDecimal("100000");

            Account account = Account.builder()
                    .id(1L)
                    .ownerName("John Doe")
                    .accountNumber(accountNumber)
                    .balance(new BigDecimal("500000"))
                    .createdAt(LocalDateTime.now())
                    .build();

            WithdrawRequest request = WithdrawRequest.builder()
                    .accountNumber(accountNumber)
                    .amount(amount)
                    .build();

            when(accountRepository.findByAccountNumberWithLock(accountNumber)).thenReturn(Optional.of(account));
            when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));
            when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));

            // Act
            walletService.withdraw(request);

            // Assert: inspect the transaction persisted to the repository
            ArgumentCaptor<Transaction> txCaptor = ArgumentCaptor.forClass(Transaction.class);
            verify(transactionRepository).save(txCaptor.capture());

            Transaction saved = txCaptor.getValue();
            assertThat(saved.getType()).isEqualTo(TransactionType.WITHDRAWAL);
            assertThat(saved.getStatus()).isEqualTo(TransactionStatus.SUCCESS);
            assertThat(saved.getAmount()).isEqualByComparingTo(amount);
            assertThat(saved.getTargetAccount()).isNull();
            assertThat(saved.getSourceAccount()).isNotNull();
        }
    }
}
