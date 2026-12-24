-- 수집 봇 직접 등록(Specification#6): 공연을 직접 등록한 관리자·수집 봇의 user.id와 수집 봇 계정을 추가한다.
-- KOPIS 수집분과 이 마이그레이션 이전 행의 created_by는 NULL이다.
ALTER TABLE concert ADD COLUMN created_by bigint;

-- 봇 계정은 DB 역할을 늘리지 않고 USER로 둔다. ROLE_BOT은 X-Bot-Key 인증에만 붙는다.
INSERT INTO "user" (provider, provider_id, role, status, created_at, updated_at)
VALUES ('service', 'collector-bot', 'USER', 'ACTIVE', now(), now())
ON CONFLICT (provider, provider_id) DO NOTHING;
