CREATE INDEX `IX_LoginOtpTokens_Purpose_Target` ON `LoginOtpTokens` (`Purpose`, `Target`);
CREATE INDEX `IX_LoginOtpTokens_ExpiresAt` ON `LoginOtpTokens` (`ExpiresAt`);
