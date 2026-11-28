# language: es
Característica: TS10 - Consulta de mediciones y series por minuto
  Como cliente autenticado de la plataforma
  Quiero consultar las mediciones de una sala en un rango de tiempo
  Para ver su serie por minuto

  Escenario: Consulta exitosa de la serie por minuto
    Dado un cliente autenticado como "MEMBER"
    Y una sala existente con lecturas a las "2026-11-10T09:59:00Z", "2026-11-10T10:00:00Z", "2026-11-10T10:01:00Z" y "2026-11-10T10:05:00Z"
    Cuando consulto las lecturas de la sala desde "2026-11-10T10:00:00Z" hasta "2026-11-10T10:02:00Z"
    Entonces la respuesta de lecturas tiene estado 200
    Y la serie devuelta contiene solo los minutos "2026-11-10T10:00:00Z" y "2026-11-10T10:01:00Z"

  Escenario: Rango temporal inválido
    Dado un cliente autenticado como "MEMBER"
    Y una sala existente con lecturas a las "2026-11-10T10:00:00Z", "2026-11-10T10:01:00Z", "2026-11-10T10:02:00Z" y "2026-11-10T10:03:00Z"
    Cuando consulto las lecturas de la sala desde "2026-11-10T11:00:00Z" hasta "2026-11-10T10:00:00Z"
    Entonces la respuesta de lecturas tiene estado 400
    Y el código de error de lecturas es "MONITORING_RANGE_INVERTED"

  Escenario: Sala inexistente
    Dado un cliente autenticado como "MEMBER"
    Y una sala que no existe
    Cuando consulto las lecturas de la sala desde "2026-11-10T10:00:00Z" hasta "2026-11-10T10:02:00Z"
    Entonces la respuesta de lecturas tiene estado 404
    Y el código de error de lecturas es "MONITORING_ROOM_NOT_FOUND"
