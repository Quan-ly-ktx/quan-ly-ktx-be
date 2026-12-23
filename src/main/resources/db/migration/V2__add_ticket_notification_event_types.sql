ALTER TABLE notifications
    DROP CONSTRAINT notifications_event_type_check;

ALTER TABLE notifications
    ADD CONSTRAINT notifications_event_type_check
    CHECK (event_type IN (
        'INVOICE_ISSUED',
        'INVOICE_DUE',
        'INVOICE_OVERDUE',
        'PAYMENT_CONFIRMED',
        'PAYMENT_PROOF_REJECTED',
        'VIOLATION_CREATED',
        'VEHICLE_REGISTRATION_REJECTED',
        'VEHICLE_CHANGE_APPROVED',
        'VEHICLE_CHANGE_REJECTED',
        'TICKET_CREATED',
        'TICKET_ASSIGNED',
        'TICKET_STATUS_UPDATED',
        'TICKET_RESOLVED'
    ));
