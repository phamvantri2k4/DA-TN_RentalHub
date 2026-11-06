package rentalhub_be.controllers;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rentalhub_be.common.exception.AppException;
import rentalhub_be.common.exception.ErrorCode;
import rentalhub_be.common.response.SuccessResponse;
import rentalhub_be.config.AuthPrincipal;
import rentalhub_be.dto.bankaccount.BankAccountRequest;
import rentalhub_be.dto.bankaccount.BankAccountResponse;
import rentalhub_be.services.UserBankAccountService;

/**
 * Tài khoản ngân hàng mặc định của chủ trọ — dùng làm tài khoản nhận tiền thanh
 * toán hóa đơn và sinh mã QR VietQR. Mỗi người dùng tối đa 1 tài khoản mặc định.
 */
@RestController
@RequestMapping("/api/users/me/bank-account")
@PreAuthorize("hasRole('OWNER')")
public class BankAccountController {

    private final UserBankAccountService userBankAccountService;

    public BankAccountController(UserBankAccountService userBankAccountService) {
        this.userBankAccountService = userBankAccountService;
    }

    /** Tài khoản ngân hàng mặc định của chủ trọ (404 nếu chưa cấu hình). */
    @GetMapping
    public ResponseEntity<SuccessResponse<BankAccountResponse>> getMyBankAccount(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        BankAccountResponse result = userBankAccountService
                .readDefaultBankAccountResponse(principal.accountId())
                .orElseThrow(() -> new AppException(ErrorCode.BANK_ACCOUNT_NOT_FOUND,
                        "Chưa cấu hình tài khoản ngân hàng nhận tiền.",
                        org.springframework.http.HttpStatus.NOT_FOUND));
        return ResponseEntity.ok(SuccessResponse.ok(
                "Lấy tài khoản ngân hàng thành công", result));
    }

    /** Tạo mới hoặc cập nhật tài khoản ngân hàng mặc định (UPSERT). */
    @PutMapping
    public ResponseEntity<SuccessResponse<BankAccountResponse>> upsertMyBankAccount(
            Authentication authentication,
            @Valid @RequestBody BankAccountRequest request) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        BankAccountResponse result = userBankAccountService.upsertDefaultBankAccount(
                principal.accountId(), request);
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã lưu tài khoản ngân hàng nhận tiền", result));
    }

    /** Xoá tài khoản ngân hàng mặc định. */
    @DeleteMapping
    public ResponseEntity<SuccessResponse<Void>> deleteMyBankAccount(
            Authentication authentication) {
        AuthPrincipal principal = (AuthPrincipal) authentication.getPrincipal();
        userBankAccountService.deleteDefaultBankAccount(principal.accountId());
        return ResponseEntity.ok(SuccessResponse.ok(
                "Đã xoá tài khoản ngân hàng nhận tiền", null));
    }
}
