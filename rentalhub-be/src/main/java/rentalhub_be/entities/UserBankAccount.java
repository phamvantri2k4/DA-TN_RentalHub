package rentalhub_be.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * Tài khoản ngân hàng của người dùng; tính năng hóa đơn chỉ đọc tài khoản
 * mặc định của chủ trọ để hiển thị hướng dẫn chuyển khoản trên trang hóa đơn.
 */
@Entity
@Table(name = "UserBankAccounts")
@Getter
@Setter
@NoArgsConstructor
public class UserBankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "Id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "UserId", nullable = false)
    private User user;

    @Column(name = "BankId", nullable = false, length = 50)
    private String bankId;

    @Column(name = "BankName", length = 150)
    private String bankName;

    @Column(name = "BankAccountNo", nullable = false, length = 50)
    private String bankAccountNo;

    @Column(name = "BankAccountName", length = 150)
    private String bankAccountName;

    @Column(name = "IsDefault", nullable = false)
    private boolean isDefault;

    @Generated(event = EventType.INSERT)
    @Column(name = "CreatedAt", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;
}
