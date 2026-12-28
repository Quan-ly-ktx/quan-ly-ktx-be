package com.uit.dormmanagement.dtos.response.ticket;

import org.springframework.core.io.Resource;

public record TicketImageContent(
    Resource resource, String contentType, long contentLength, String downloadFilename) {}
