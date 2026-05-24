package com.fintech.digital_wallet.repository;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.fintech.digital_wallet.domain.entity.transaction.Transaction;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {


    /*
        Trong query này có tạo implicit join với bảng account để  lấy thông tin của sourceAccount và targetAccount.
        Do bên hàm getAllTransactionsByAccountNumber trong WalletServiceImpl cần lấy thông tin của sourceAccount và targetAccount để map sang TransactionDTO,
        nên cần phải join với bảng account để lọc ra các transaction liên quan đến account đó

        Nếu sử dụng query mặc định với implicit join thì các bản ghi transaction có source_account_id bằng null sẽ bị bỏ qua,
        kết hợp với việc mapToTransactionDTO gây ra N + 1 query

        Do đó sử dụng kết hợp LEFT JOIN và FETCH trực tiếp luôn trong query đầu để
        fix N + 1 query và đảm bảo lấy được tất cả transaction liên quan đến account, kể cả những transaction có source_account_id bằng null
        
        Page<T> thực hiện việc trả về data query và count query riêng biệt 
        VIệc thực hiện countQuery ở đây nhằm mục đích trả về số lượng object và tránh việc render luôn cả Account trong chỉ yêu cầu lấy số lượng records được trả về
        
    */
    @Query(
        value = """
           SELECT t FROM Transaction t
           LEFT JOIN FETCH t.sourceAccount sa
           LEFT JOIN FETCH t.targetAccount ta     
           WHERE t.sourceAccount.accountNumber = :accountNumber OR
                 t.targetAccount.accountNumber = :accountNumber
        """,
        countQuery = """
            SELECT count(t) FROM Transaction t
            LEFT JOIN t.sourceAccount sa
            LEFT JOIN t.targetAccount ta
            WHERE t.sourceAccount.accountNumber = :accountNumber OR
                  t.targetAccount.accountNumber = :accountNumber
        """
    )
    Page<Transaction> findByAccountNumber (String accountNumber, Pageable pageable);
}
