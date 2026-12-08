ALTER TABLE tb_otps
    DROP CONSTRAINT otps_user,
    ADD CONSTRAINT otps_user FOREIGN KEY (user_id) REFERENCES tb_users (id) ON DELETE CASCADE;
