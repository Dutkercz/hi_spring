CREATE TABLE tb_otps
(
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    otp_hash VARCHAR(255) NOT NULL,
    is_valid BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL,

    CONSTRAINT otps_user FOREIGN KEY (user_id) REFERENCES tb_users (id) ON DELETE CASCADE
);
