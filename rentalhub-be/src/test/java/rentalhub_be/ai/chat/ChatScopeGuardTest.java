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
    void blocksGeneralOffTopicQueriesWithLocationOrAmenities() {
        for (String message : List.of(
                "tôi muốn tìm quán nước ở quy nhơn",
                "toi muon tim quan nuoc o quy nhon",
                "quán nước quy nhơn",
                "quán nước ở quy nhơn",
                "tìm quán cà phê gần đại học quy nhơn",
                "quán cà phê có máy lạnh ở quy nhơn",
                "tôi muốn tìm nhà hàng ở quy nhơn",
                "quán nước 20k ở quy nhơn",
                "gần quán nước",
                "phòng massage ở quy nhơn",
                "tôi muốn thuê váy",
                "trò chuyện vui vẻ")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void keepsRentalQueriesWithRoomSubjectInScope() {
        for (String message : List.of(
                "tìm phòng ở quy nhơn",
                "phòng dưới 2 triệu",
                "phòng trong bán kính 5 km",
                "phòng ở vũng tàu",
                "gần trường nhất",
                "giá 2 triệu thì sao")) {
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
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
    void blocksNonRentalRoomsEvenWithLocationHints() {
        for (String message : List.of(
                "tôi cần tìm phòng ăn ở quy nhơn",
                "tôi cần tìm phòng ăn ở đại học quy nhơn",
                "tôi cần tìm phòng tắm ở quy nhơn",
                "toi can tim phong an o quy nhon",
                "toi can tim phong an o dai hoc quy nhon",
                "toi can tim phong tam o quy nhon",
                "tìm phòng ăn",
                "tìm phòng tắm")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
        for (String room : List.of(
                "phòng vệ sinh", "phòng khách", "phòng bếp", "phòng học", "phòng thi",
                "phòng họp", "phòng làm việc", "phòng thí nghiệm", "phòng trà",
                "phòng karaoke", "phòng net", "phòng khám")) {
            String message = "tôi cần tìm " + room + " ở quy nhơn";
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void keepsExplicitRentalHousingTypesInScope() {
        for (String housing : List.of(
                "phòng trọ", "nhà trọ", "căn hộ", "chung cư", "ký túc xá", "ở ghép",
                "nhà nguyên căn", "phòng cho thuê")) {
            String message = "tìm " + housing + " ở quy nhơn";
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void keepsRentalAmenitiesAndRejectsOffTopicCookingAndFoodRooms() {
        for (String message : List.of(
                "tìm phòng trọ có chỗ nấu ăn ở Quy Nhơn",
                "tìm căn hộ có bếp ở Quy Nhơn",
                "phòng có chỗ để xe",
                "tìm phòng trọ có phòng tắm riêng")) {
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
        }
        assertTrue(ChatScopeGuard.isOutOfScope("tôi cần tìm phòng ăn ở Quy Nhơn"));
        assertTrue(ChatScopeGuard.isOutOfScope("tôi muốn nấu ăn"));
    }

    @Test
    void appliesCoAmenityExceptionPerOccurrence() {
        assertFalse(ChatScopeGuard.isOutOfScope("phòng có phòng tắm riêng ở Quy Nhơn"));
        assertFalse(ChatScopeGuard.isOutOfScope("phòng có phòng vệ sinh riêng"));
        assertTrue(ChatScopeGuard.isOutOfScope("tìm phòng tắm"));
        assertTrue(ChatScopeGuard.isOutOfScope("tìm phòng tắm riêng"));
        assertTrue(ChatScopeGuard.isOutOfScope(
                "tìm phòng có phòng tắm riêng và phòng tắm chung"));
    }

    @Test
    void tightensShortMessagesUnlessTheyHaveARealSignal() {
        for (String message : List.of("kể chuyện cười", "chơi cờ vua", "giá rẻ")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
        for (String message : List.of(
                "hcm", "tphcm", "tp hcm", "sai gon", "sg", "hn", "dn", "hp", "ct", "qn",
                "dưới 2 triệu", "đại học quy nhơn", "có máy lạnh", "chào bạn", "xin chào")) {
            assertFalse(ChatScopeGuard.isOutOfScope(message), message);
        }
    }

    @Test
    void blocksUnknownRoomAttributesAndKeepsKnownOnes() {
        for (String message : List.of(
                "tôi muốn tìm phòng có hoa hậu",
                "tôi muốn tìm phòng có hoa hậu ở quy nhơn",
                "tôi muốn tìm phòng có hoa hậu ở đại học quy nhơn",
                "phòng có hoa hậu",
                "tôi muốn nấu ăn")) {
            assertTrue(ChatScopeGuard.isOutOfScope(message), message);
        }
        for (String message : List.of(
                "phòng có chỗ để xe",
                "phòng có máy lạnh",
                "phòng có ban công",
                "phòng có gác",
                "phòng có phòng tắm riêng",
                "tìm phòng trọ có chỗ nấu ăn ở Quy Nhơn",
                "tìm căn hộ có bếp ở Quy Nhơn",
                "phòng trọ gần khách sạn Mường Thanh",
                "phòng có nấu ăn",
                "tìm phòng có chỗ nấu ăn",
                "phòng có chỗ để xe và máy lạnh")) {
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