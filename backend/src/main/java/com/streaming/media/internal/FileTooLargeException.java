package com.streaming.media.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.util.unit.DataSize;
import org.springframework.web.ErrorResponseException;

// o detalhe muda entre vídeo e capa e mostra o limite em vigor
class FileTooLargeException extends ErrorResponseException {

    private static final String DETAIL_CODE = "problemDetail." + FileTooLargeException.class.getName();

    private FileTooLargeException(String kind, DataSize limit) {
        super(HttpStatus.CONTENT_TOO_LARGE, ProblemDetail.forStatus(HttpStatus.CONTENT_TOO_LARGE), null,
                DETAIL_CODE + "." + kind, new Object[] {readable(limit)});
    }

    static FileTooLargeException video(DataSize limit) {
        return new FileTooLargeException("video", limit);
    }

    static FileTooLargeException cover(DataSize limit) {
        return new FileTooLargeException("cover", limit);
    }

    static String readable(DataSize size) {
        long bytes = size.toBytes();
        if (bytes % DataSize.ofGigabytes(1).toBytes() == 0) {
            return size.toGigabytes() + " GB";
        }
        if (bytes % DataSize.ofMegabytes(1).toBytes() == 0) {
            return size.toMegabytes() + " MB";
        }
        if (bytes % DataSize.ofKilobytes(1).toBytes() == 0) {
            return size.toKilobytes() + " KB";
        }
        return bytes + " bytes";
    }
}
