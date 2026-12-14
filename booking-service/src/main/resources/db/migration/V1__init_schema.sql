-- 1. Таблица мастеров салона
CREATE TABLE masters (
                         id BIGSERIAL PRIMARY KEY,
                         name VARCHAR(100) NOT NULL,
                         specialization VARCHAR(100) NOT NULL,
                         is_active BOOLEAN NOT NULL DEFAULT TRUE,
                         created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- 2. Таблица услуг
CREATE TABLE services (
                          id BIGSERIAL PRIMARY KEY,
                          title VARCHAR(150) NOT NULL,
                          duration_minutes INT NOT NULL CHECK (duration_minutes > 0),
                          price NUMERIC(10, 2) NOT NULL CHECK (price >= 0)
);

-- 3. Основная таблица записей (bookings)
CREATE TABLE bookings (
                          id BIGSERIAL PRIMARY KEY,
                          client_name VARCHAR(100) NOT NULL,
                          client_phone VARCHAR(20) NOT NULL,
                          master_id BIGINT NOT NULL REFERENCES masters(id),
                          service_id BIGINT NOT NULL REFERENCES services(id),
                          start_time TIMESTAMP WITH TIME ZONE NOT NULL,
                          end_time TIMESTAMP WITH TIME ZONE NOT NULL,
                          status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED',
                          version BIGINT NOT NULL DEFAULT 0, -- для Optimistic Locking (защита от гонок)
                          created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    -- Защита на уровне БД: нельзя записать одного мастера на одно и то же время
                          CONSTRAINT uq_master_start_time UNIQUE (master_id, start_time),
                          CONSTRAINT chk_booking_time CHECK (end_time > start_time)
);

-- Индекс для быстрого поиска расписания конкретного мастера
CREATE INDEX idx_bookings_master_time ON bookings (master_id, start_time);

-- 4. Таблица Transactional Outbox (для надежной отправки событий Амишке в Kafka)
CREATE TABLE outbox_events (
                               id UUID PRIMARY KEY,
                               aggregate_type VARCHAR(50) NOT NULL,
                               aggregate_id VARCHAR(50) NOT NULL,
                               event_type VARCHAR(50) NOT NULL,
                               payload JSONB NOT NULL,
                               status VARCHAR(20) NOT NULL DEFAULT 'NEW',
                               created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_outbox_status_created ON outbox_events (status, created_at) WHERE status = 'NEW';

-- 5. Тестовые данные (сразу добавляем мастеров и услуги в салон)
-- 5. Seed data (masters and services)
INSERT INTO masters (name, specialization) VALUES
                                               ('Alina Smirnova', 'Top Stylist / Colorist'),
                                               ('Karina Volkova', 'Nail Artist & Pedicurist'),
                                               ('Diana Lebedeva', 'Brow & Makeup Artist');

INSERT INTO services (title, duration_minutes, price) VALUES
                                                          ('Complex Airtouch Coloring', 180, 12000.00),
                                                          ('Women Haircut & Styling', 60, 3500.00),
                                                          ('Gel Polish Manicure', 90, 2800.00),
                                                          ('Brow Architecture & Tinting', 45, 1800.00);