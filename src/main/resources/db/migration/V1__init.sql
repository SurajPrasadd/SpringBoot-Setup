-- Users first (created_by / updated_by self-reference; nullable for bootstrap)
CREATE TABLE users (
                       id            SERIAL PRIMARY KEY,
                       name          VARCHAR(150) NOT NULL,
                       email         VARCHAR(255) NOT NULL UNIQUE,
                       password_hash VARCHAR(255) NOT NULL,
                       created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                       created_by    INTEGER      REFERENCES users (id),
                       updated_at    TIMESTAMPTZ,
                       updated_by    INTEGER      REFERENCES users (id)
);

CREATE UNIQUE INDEX idx_users_email ON users (email);

-- Roles
CREATE TABLE roles (
                       id          SERIAL PRIMARY KEY,
                       name        VARCHAR(50)  NOT NULL UNIQUE,
                       description VARCHAR(255),
                       created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                       created_by  INTEGER      REFERENCES users (id),
                       updated_at  TIMESTAMPTZ,
                       updated_by  INTEGER      REFERENCES users (id)
);

CREATE UNIQUE INDEX idx_roles_name ON roles (name);

-- User ↔ Role join table
CREATE TABLE user_roles (
                            user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                            role_id INTEGER NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
                            PRIMARY KEY (user_id, role_id)
);

CREATE INDEX idx_user_roles_user_id ON user_roles (user_id);
CREATE INDEX idx_user_roles_role_id ON user_roles (role_id);

-- User sessions (refresh tokens)
CREATE TABLE user_sessions (
                               id           SERIAL PRIMARY KEY,
                               session_id   UUID         NOT NULL UNIQUE,
                               user_id      INTEGER      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                               refresh_hash VARCHAR(255) NOT NULL,
                               user_agent   VARCHAR(512),
                               expires_at   TIMESTAMPTZ  NOT NULL,
                               revoked_at   TIMESTAMPTZ,
                               created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                               created_by   INTEGER      REFERENCES users (id),
                               updated_at   TIMESTAMPTZ,
                               updated_by   INTEGER      REFERENCES users (id)
);

CREATE UNIQUE INDEX idx_user_sessions_session_id ON user_sessions (session_id);
CREATE INDEX idx_user_sessions_user_id ON user_sessions (user_id);
CREATE INDEX idx_user_sessions_expires_at ON user_sessions (expires_at);

-- Basic-auth machine clients (same client_id may have multiple pattern rows)
CREATE TABLE basic_auth_clients (
                                    id            SERIAL PRIMARY KEY,
                                    client_id     VARCHAR(100) NOT NULL,
                                    client_secret VARCHAR(255) NOT NULL,
                                    pattern       VARCHAR(255) NOT NULL,
                                    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
                                    created_by    INTEGER      REFERENCES users (id),
                                    updated_at    TIMESTAMPTZ,
                                    updated_by    INTEGER      REFERENCES users (id)
);

CREATE INDEX idx_basic_auth_clients_client_id ON basic_auth_clients (client_id);

-- Seed default roles (no user yet → created_by NULL)
INSERT INTO roles (name, description, created_by)
VALUES ('USER', 'Default user role', NULL),
       ('ADMIN', 'Administrator role', NULL),
       ('VENDOR', 'Seller / vendor role', NULL);

