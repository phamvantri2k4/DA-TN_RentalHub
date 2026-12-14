package rentalhub_be.ai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ChatScopeGuardTest {

    @Test
    void blocksLodgingThatIsNotRoomRental() {
        for (String message : List.of(
                "tôi muốn thuê khách sạn ở thành phố quy nhơn",
                "đặt phòng khách sạn giúp mình",
                "tìm homestay đà lạt",
                "thuê resort nghỉ dưỡng",
                "thuê phòng khách sạn 2 đêm",
                "tìm phòng nghỉ qua đêm",
                "thuê nhà nghỉ gần biển")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void blocksUnrelatedDomains() {
        for (String message : List.of(
                "tôi muốn đi học",
                "mình muốn ăn cơm",
                "mún ăn cơm",
                "đặt vé máy bay đi Hà Nội",
                "thuê xe máy một ngày",
                "xem phim tối nay")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void blocksOffTopicSentencesWithoutKeyword() {
        for (String message : List.of(
                "làm sao để chăm sóc cây cảnh",
                "tôi muốn học chơi đàn piano",
                "kể cho mình một câu chuyện cười",
                "giải thích giúp mình về hệ mặt trời")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void keepsRoomRentalQueriesInScope() {
        for (String message : List.of(
                "tìm phòng trọ ở quy nhơn dưới 2 triệu",
                "căn hộ cho thuê ở hồ chí minh",
                "phòng trọ gần khách sạn mường thanh",
                "phòng có chỗ để xe",
                "cho mình hỏi phòng 101 còn trống không",
                "hcm",
                "thuê nhà",
                "thuê nhà nguyên căn",
                "thuê trọ",
                "phòng giá rẻ cho sinh viên")) {
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void keepsShortFilterAndLocationRefinementsInScope() {
        for (String message : List.of(
                "dưới 2 triệu",
                "gần đại học quy nhơn",
                "gần đại học bách khoa hà nội",
                "ở thành phố quy nhơn",
                "2tr5 có máy lạnh",
                "cần thuê gấp trong tuần này")) {
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void enforceOverridesSearchRoomPlanForHotelPrompt() {
        ChatPlan search = new ChatPlan(ChatIntent.SEARCH_ROOM, true, "thuê khách sạn",
                "Quy Nhơn", null, null, null, null, null, List.of(), null, null, null);

        ChatPlan enforced = ChatScopeGuard.enforce("tôi muốn thuê khách sạn ở quy nhơn", search);

        assertEquals(ChatIntent.OUT_OF_SCOPE, enforced.intent());
        assertFalse(enforced.inScope());
        assertFalse(enforced.shouldSearch());
        assertEquals(null, enforced.location());
        assertTrue(enforced.directReply().contains("tìm phòng"));
    }

    @Test
    void enforceLeavesRoomRentalPlanUntouched() {
        ChatPlan search = new ChatPlan(ChatIntent.SEARCH_ROOM, true, "tìm phòng trọ",
                "Quy Nhơn", null, null, null, null, null, List.of(), null, null, null);

        ChatPlan enforced = ChatScopeGuard.enforce("tìm phòng trọ ở quy nhơn", search);

        assertSame(search, enforced);
    }
}