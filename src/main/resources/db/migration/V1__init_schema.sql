-- Estructura de la Tabla de Eventos Normalizados
CREATE TABLE IF NOT EXISTS events (
    id UUID PRIMARY KEY,
    timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    source_ip VARCHAR(45) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    username VARCHAR(100),
    raw_message TEXT NOT NULL
);

-- Índices críticos para la velocidad del motor de reglas
CREATE INDEX IF NOT EXISTS idx_events_ip_type ON events(source_ip, event_type);
CREATE INDEX IF NOT EXISTS idx_events_timestamp ON events(timestamp);

-- Estructura de la Tabla de Alertas de Incidentes
CREATE TABLE IF NOT EXISTS alerts (
    id UUID PRIMARY KEY,
    rule_name VARCHAR(100) NOT NULL,
    severity VARCHAR(20) NOT NULL,
    target_ip VARCHAR(45) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status VARCHAR(20) NOT NULL
);
