package rentalhub_be.services;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.common.response.PageResponse;
import rentalhub_be.common.specification.SearchRequest;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.users.CreateUserRequest;
import rentalhub_be.dto.users.ResetUserPasswordRequest;
import rentalhub_be.dto.users.UpdateUserRequest;
import rentalhub_be.dto.users.UpdateUserStatusRequest;
import rentalhub_be.dto.users.UserResponse;
import rentalhub_be.dto.users.UserUpdateProfileRequest;
import rentalhub_be.dto.users.UserUpdateProfileResponse;
import rentalhub_be.entities.User;

public interface UserService {

    UserResponse getMyProfile(Long accountId);

    UserUpdateProfileResponse updateMyProfile(Long accountId, UserUpdateProfileRequest request);

    UserResponse updateMyAvatar(Long accountId, MultipartFile file);

    UserResponse removeMyAvatar(Long accountId);

    UserResponse verifyEmailChange(Long accountId, OtpVerifyRequest request);

    OtpChallengeResponse resendEmailChangeOtp(Long accountId, String email);

    PageResponse<UserResponse> searchUsers(SearchRequest request, Pageable pageable);

    Optional<User> findByEmail(String email);

    Optional<User> findByAccountId(Long accountId);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    User save(User user);

    OtpChallengeResponse createUser(CreateUserRequest request);

    UserResponse verifyUserCreation(OtpVerifyRequest request);

    OtpChallengeResponse resendUserCreationOtp(String email);

    UserResponse getUserDetail(Long accountId);

    UserResponse updateUser(Long accountId, UpdateUserRequest request);

    UserResponse updateUserStatus(Long accountId, UpdateUserStatusRequest request);

    UserResponse resetUserPassword(Long accountId, ResetUserPasswordRequest request);

    void requestMyAccountDeletion(Long accountId);

    boolean purgeExpiredAccount(Long accountId, LocalDateTime now);

    void deleteUser(Long accountId);
}
