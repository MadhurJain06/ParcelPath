package com.parcelpath.notification.dto;
import org.springframework.data.domain.Page;
import java.util.List;
public record PageResponse<T>(List<T> items,int page,int size,long totalItems) {
    public static <S,T> PageResponse<T> from(Page<S> p, java.util.function.Function<S,T> map){return new PageResponse<>(p.getContent().stream().map(map).toList(),p.getNumber(),p.getSize(),p.getTotalElements());}
}
