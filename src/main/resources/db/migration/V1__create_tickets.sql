CREATE TABLE category (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(100) NOT NULL UNIQUE
);

CREATE TABLE ticket (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title varchar(200) NOT NULL CHECK (btrim(title) <> ''),
    description text,
    category_id bigint NOT NULL REFERENCES category(id),
    priority varchar(10) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    status varchar(12) NOT NULL CHECK (status IN ('NEW', 'IN_PROGRESS', 'RESOLVED', 'CANCELLED')),
    created_at timestamptz NOT NULL,
    due_at timestamptz,
    closed_at timestamptz,
    CHECK ((status IN ('RESOLVED', 'CANCELLED')) = (closed_at IS NOT NULL))
);
CREATE INDEX ticket_created_idx ON ticket (created_at DESC, id DESC);

CREATE TABLE status_history (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ticket_id bigint NOT NULL REFERENCES ticket(id),
    from_status varchar(12) NOT NULL,
    to_status varchar(12) NOT NULL,
    changed_at timestamptz NOT NULL
);
CREATE INDEX status_history_ticket_idx ON status_history (ticket_id, id);

INSERT INTO category(name) VALUES ('Доступы'), ('Оборудование'), ('Программы');
