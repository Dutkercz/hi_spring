package dutkercz.hi_backend.mapper;

import dutkercz.hi_backend.dto.room.RoomForCardDto;
import dutkercz.hi_backend.dto.room.RoomResponseDto;
import dutkercz.hi_backend.dto.stay.StayResponseDto;
import dutkercz.hi_backend.model.Room;
import dutkercz.hi_backend.model.Stay;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoomMapper {

    RoomResponseDto toResponseRoomDto(Room room);

    @Mapping(target = "id", source = "room.id")
    @Mapping(target = "stay", source = "lastStay")
    @Mapping(target = "status", source = "room.status")
    RoomForCardDto toRoomForCardDto(Room room, Stay lastStay);

    @Mapping(target = "consumptions", ignore = true)
    StayResponseDto toStayActiveResponseDto(Stay stay);
}
