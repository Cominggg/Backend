-- 탈퇴 회원의 소셜 로그인 식별자를 HMAC 해시로 분리 보관한다 (개인정보처리방침 v1.2 제3조).
-- 회원과 연결하지 않도록 user_id는 두지 않고, 해시·정지 중 탈퇴 여부·만료 시각만 저장한다.
CREATE TABLE withdrawn_identity (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  identity_hash varchar(64) NOT NULL,
  suspended_withdrawal boolean NOT NULL,
  expires_at timestamp NOT NULL
);

CREATE INDEX idx_withdrawn_identity_hash ON withdrawn_identity (identity_hash);
CREATE INDEX idx_withdrawn_identity_expires_at ON withdrawn_identity (expires_at);
