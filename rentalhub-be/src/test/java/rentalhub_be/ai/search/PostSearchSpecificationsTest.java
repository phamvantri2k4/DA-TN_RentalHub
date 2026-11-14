package rentalhub_be.ai.search;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import rentalhub_be.entities.Post;
import rentalhub_be.entities.Hostel;
import rentalhub_be.entities.Room;

class PostSearchSpecificationsTest {

    @Test
    void buildsStrictAddressOnlyLocationSpecification() {
        assertNotNull(PostSearchSpecifications.locationTextMatchesAnyPhrase(
                List.of("ho chi minh", "sai gon", "hcm")));
    }

    @Test
    void emptyLocationPhrasesProduceSafeSpecification() {
        assertNotNull(PostSearchSpecifications.locationTextMatchesAnyPhrase(List.of()));
    }

    @Test
    void addressMatchKeepsHcmAddressButRejectsOtherProvinceEvenIfListingTitleMentionsHcm() {
        Post hcm = post("12 Nguyễn Văn Trỗi", "Phường 8", "TP. Hồ Chí Minh",
                "Cho thuê phòng giá rẻ ở TP HCM");
        Post giaLai = post("26 Ngô Mây", "Quy Nhơn Nam", "Tỉnh Gia Lai",
                "Cho thuê phòng giá rẻ ở TP HCM");
        List<String> cityPhrases = List.of("ho chi minh", "sai gon", "hcm", "tphcm");

        org.junit.jupiter.api.Assertions.assertTrue(
                PostSearchSpecifications.addressMatchesAnyPhrase(hcm, cityPhrases));
        org.junit.jupiter.api.Assertions.assertFalse(
                PostSearchSpecifications.addressMatchesAnyPhrase(giaLai, cityPhrases));
    }

    private Post post(String address, String ward, String province, String title) {
        Hostel hostel = new Hostel();
        hostel.setAddress(address);
        hostel.setWard(ward);
        hostel.setProvince(province);
        Room room = new Room();
        room.setHostel(hostel);
        Post post = new Post();
        post.setTitle(title);
        post.setRoom(room);
        return post;
    }
}
