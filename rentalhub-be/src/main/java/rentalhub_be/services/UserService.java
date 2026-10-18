package rentalhub_be.services;

import java.util.Optional;
import org.springframework.web.multipart.MultipartFile;
import rentalhub_be.dto.auth.OtpChallengeResponse;
import rentalhub_be.dto.auth.OtpVerifyRequest;
import rentalhub_be.dto.user.PatchProfileRequest;
import rentalhub_be.dto.user.UpdateProfileResponse;
import rentalhub_be.dto.user.UserProfileDetail;
import rentalhub_be.entities.User;

public interface UserService {

    UserProfileDetail getMyProfile(Long accountId);

    UpdateProfileResponse updateMyProfile(Long accountId, PatchProfileRequest request);

    UserProfileDetail updateMyAvatar(Long accountId, MultipartFile file);

    UserProfileDetail removeMyAvatar(Long accountId);

    UserProfileDetail verifyEmailChange(Long accountId, OtpVerifyRequest request);

    OtpChallengeResponse resendEmailChangeOtp(Long accountId, String email);

    Optional<User> findByEmail(String email);

    Optional<User> findByAccountId(Long accountId);

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    User save(User user);
}
