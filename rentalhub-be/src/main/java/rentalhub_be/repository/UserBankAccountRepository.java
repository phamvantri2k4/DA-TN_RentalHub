package rentalhub_be.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import rentalhub_be.entities.UserBankAccount;

/**
 * Chỉ đọc tài khoản ngân hàng; tính năng hóa đơn không ghi dữ liệu vào bảng.
 */
public interface UserBankAccountRepository extends JpaRepository<UserBankAccount, Long> {

    /**
     * Tài khoản mặc định của người dùng. UQ_UserBankAccounts_DefaultPerUser bảo
     * đảm tối đa một bản ghi; OrderById để có hành vi xác định nếu dữ liệu lệch.
     *
     * <p>Dùng JPQL tường minh thay cho derived query {@code ...AndDefaultTrue...}:
     * derived query hiểu {@code DefaultTrue} thành thuộc tính {@code default}
     * (không tồn tại) nên ném {@code UnknownPathException} lúc chạy. JPQL còn
     * được Hibernate kiểm tra ngay khi khởi động.
     */
    @Query("""
            SELECT account FROM UserBankAccount account
            WHERE account.user.id = :userId AND account.isDefault = true
            ORDER BY account.id ASC
            """)
    List<UserBankAccount> findDefaultByUserId(@Param("userId") Long userId);
}