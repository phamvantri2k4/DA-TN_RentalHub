package rentalhub_be.common.exception;

public final class ErrorCode {

    private ErrorCode() {
    }

    public static final String AUTH_USERNAME_EXISTS = "AUTH_USERNAME_EXISTS";
    public static final String AUTH_EMAIL_EXISTS = "AUTH_EMAIL_EXISTS";
    public static final String AUTH_EMAIL_NOT_FOUND = "AUTH_EMAIL_NOT_FOUND";
    public static final String AUTH_ACCOUNT_NOT_FOUND = "AUTH_ACCOUNT_NOT_FOUND";
    public static final String AUTH_PHONE_EXISTS = "AUTH_PHONE_EXISTS";
    public static final String AUTH_PASSWORD_TOO_LONG = "AUTH_PASSWORD_TOO_LONG";
    public static final String AUTH_PASSWORD_INCORRECT = "AUTH_PASSWORD_INCORRECT";
    public static final String AUTH_PASSWORD_UNCHANGED = "AUTH_PASSWORD_UNCHANGED";
    public static final String AUTH_INVALID_CREDENTIALS = "AUTH_INVALID_CREDENTIALS";
    public static final String AUTH_ACCOUNT_LOCKED = "AUTH_ACCOUNT_LOCKED";
    public static final String AUTH_ACCOUNT_INACTIVE = "AUTH_ACCOUNT_INACTIVE";
    public static final String AUTH_UNAUTHORIZED = "AUTH_UNAUTHORIZED";
    public static final String AUTH_FORBIDDEN = "AUTH_FORBIDDEN";
    public static final String AUTH_TOKEN_INVALID = "AUTH_TOKEN_INVALID";
    public static final String AUTH_TOKEN_EXPIRED = "AUTH_TOKEN_EXPIRED";
    public static final String AUTH_REFRESH_TOKEN_NOT_FOUND = "AUTH_REFRESH_TOKEN_NOT_FOUND";
    public static final String AUTH_REFRESH_TOKEN_REVOKED = "AUTH_REFRESH_TOKEN_REVOKED";
    public static final String AUTH_REFRESH_TOKEN_EXPIRED = "AUTH_REFRESH_TOKEN_EXPIRED";
    public static final String AUTH_OTP_SESSION_INVALID = "AUTH_OTP_SESSION_INVALID";
    public static final String AUTH_OTP_SESSION_NOT_FOUND = "AUTH_OTP_SESSION_NOT_FOUND";
    public static final String AUTH_OTP_EXPIRED = "AUTH_OTP_EXPIRED";
    public static final String AUTH_OTP_MAX_ATTEMPTS = "AUTH_OTP_MAX_ATTEMPTS";
    public static final String AUTH_OTP_INCORRECT = "AUTH_OTP_INCORRECT";
    public static final String AUTH_EMAIL_UNDELIVERABLE = "AUTH_EMAIL_UNDELIVERABLE";
    public static final String AUTH_EMAIL_SEND_FAILED = "AUTH_EMAIL_SEND_FAILED";
    public static final String AUTH_OTP_GENERATION_FAILED = "AUTH_OTP_GENERATION_FAILED";
    public static final String AVATAR_FILE_EMPTY = "AVATAR_FILE_EMPTY";
    public static final String AVATAR_FILE_TOO_LARGE = "AVATAR_FILE_TOO_LARGE";
    public static final String AVATAR_FILE_UNSUPPORTED = "AVATAR_FILE_UNSUPPORTED";
    public static final String AVATAR_IMAGE_INVALID = "AVATAR_IMAGE_INVALID";
    public static final String AVATAR_STORAGE_UNAVAILABLE = "AVATAR_STORAGE_UNAVAILABLE";
    public static final String AVATAR_STORAGE_FAILED = "AVATAR_STORAGE_FAILED";
    public static final String ENV_VALIDATION_FAILED = "ENV_VALIDATION_FAILED";
    public static final String REGISTRATION_CONFLICT = "REGISTRATION_CONFLICT";
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String INTERNAL_SERVER_ERROR = "INTERNAL_SERVER_ERROR";
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String USER_DELETE_CONFLICT = "USER_DELETE_CONFLICT";
    public static final String HOSTEL_NOT_FOUND = "HOSTEL_NOT_FOUND";
    public static final String HOSTEL_DELETE_CONFLICT = "HOSTEL_DELETE_CONFLICT";
    public static final String ROOM_NAME_EXISTS = "ROOM_NAME_EXISTS";
    public static final String ROOM_NOT_FOUND = "ROOM_NOT_FOUND";
    public static final String ROOM_DELETE_CONFLICT = "ROOM_DELETE_CONFLICT";
    public static final String ROOM_STATUS_UPDATE_CONFLICT = "ROOM_STATUS_UPDATE_CONFLICT";
    public static final String POST_ALREADY_EXISTS = "POST_ALREADY_EXISTS";
    public static final String POST_ROOM_NOT_AVAILABLE = "POST_ROOM_NOT_AVAILABLE";
    public static final String ROOM_IMAGE_NOT_FOUND = "ROOM_IMAGE_NOT_FOUND";
    public static final String ROOM_IMAGE_LIMIT_REACHED = "ROOM_IMAGE_LIMIT_REACHED";
    public static final String ROOM_IMAGE_ORDER_INVALID = "ROOM_IMAGE_ORDER_INVALID";
    public static final String ROOM_IMAGE_FILE_EMPTY = "ROOM_IMAGE_FILE_EMPTY";
    public static final String ROOM_IMAGE_FILE_TOO_LARGE = "ROOM_IMAGE_FILE_TOO_LARGE";
    public static final String ROOM_IMAGE_FILE_UNSUPPORTED = "ROOM_IMAGE_FILE_UNSUPPORTED";
    public static final String ROOM_IMAGE_INVALID = "ROOM_IMAGE_INVALID";
    public static final String ROOM_IMAGE_STORAGE_UNAVAILABLE = "ROOM_IMAGE_STORAGE_UNAVAILABLE";
    public static final String ROOM_IMAGE_STORAGE_FAILED = "ROOM_IMAGE_STORAGE_FAILED";
    public static final String POST_NOT_FOUND = "POST_NOT_FOUND";
    public static final String POST_DELETE_CONFLICT = "POST_DELETE_CONFLICT";
    public static final String POST_STATUS_UPDATE_CONFLICT = "POST_STATUS_UPDATE_CONFLICT";
    public static final String RENTAL_REQUEST_ALREADY_EXISTS = "RENTAL_REQUEST_ALREADY_EXISTS";
    public static final String RENTAL_REQUEST_NOT_FOUND = "RENTAL_REQUEST_NOT_FOUND";
    public static final String RENTAL_REQUEST_STATUS_UPDATE_CONFLICT = "RENTAL_REQUEST_STATUS_UPDATE_CONFLICT";
    public static final String RENTAL_REQUEST_ROOM_NOT_AVAILABLE = "RENTAL_REQUEST_ROOM_NOT_AVAILABLE";
    public static final String RENTAL_CONTRACT_ALREADY_EXISTS = "RENTAL_CONTRACT_ALREADY_EXISTS";
    public static final String RENTAL_CONTRACT_CREATE_CONFLICT = "RENTAL_CONTRACT_CREATE_CONFLICT";
    public static final String RENTAL_CONTRACT_NOT_FOUND = "RENTAL_CONTRACT_NOT_FOUND";
    public static final String RENTAL_CONTRACT_UPDATE_CONFLICT = "RENTAL_CONTRACT_UPDATE_CONFLICT";
    public static final String RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT = "RENTAL_CONTRACT_STATUS_UPDATE_CONFLICT";
    public static final String ROOM_TENANT_NO_PRIMARY_TENANT = "ROOM_TENANT_NO_PRIMARY_TENANT";
    public static final String ROOM_TENANT_NOT_FOUND = "ROOM_TENANT_NOT_FOUND";
    public static final String ROOM_TENANT_MOVE_OUT_CONFLICT = "ROOM_TENANT_MOVE_OUT_CONFLICT";
}
