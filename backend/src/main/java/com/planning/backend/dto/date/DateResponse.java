package com.planning.backend.dto.date;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.planning.backend.dto.ImageSize;
import com.planning.backend.dto.user.UserResponse;
import com.planning.backend.entity.DateStatus;

// Побачення у відповідях API разом з авторами та фото.
//   secret — заплановане як таємне.
//   hidden — чуже таємне побачення, як його бачить партнер: назва "Таємне побачення", без фото й опису,
//            createdAt = null, а id від'ємний, щоб не збігався з ідеєю і її не можна було вгадати.
//            Саму ідею партнер тим часом бачить у списку як звичайну ідею.
//   latitude / longitude — точка на мапі побачень (null — місце не вказане).
//   notes — записки, які мені можна бачити: моя, а партнерова — лише якщо я вже написав(ла) свою;
//   partnerNoteWaiting — партнер уже написав, а я ще ні (записка чекає на мою).
public record DateResponse(
        Long id,
        String title,
        String description,
        String coverImageUrl,
        ImageSize coverSize, // null — розміри невідомі
        DateStatus status,
        Instant createdAt,
        UserResponse createdBy,
        LocalDate plannedDate,
        String plannedNote,
        UserResponse initiatedBy,
        LocalDate completedAt,
        List<DatePhotoResponse> photos,
        boolean secret,
        boolean hidden,
        Double latitude,
        Double longitude,
        List<DateNoteResponse> notes,
        boolean partnerNoteWaiting) {
}
