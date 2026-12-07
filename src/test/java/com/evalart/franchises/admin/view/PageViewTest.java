package com.evalart.franchises.admin.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PageViewTest {

    @Test
    void paramsAreClampedToSaneValues() {
        assertThat(PageParams.of(-3, 0)).isEqualTo(new PageParams(0, 25));
        assertThat(PageParams.of(2, 5000)).isEqualTo(new PageParams(2, 100));
        assertThat(PageParams.of(null, null)).isEqualTo(new PageParams(0, 25));
    }

    @Test
    void slicesTheRequestedPageAndExposesNavigation() {
        List<Integer> all = IntStream.range(0, 60).boxed().toList();

        PageView<Integer> middle = PageView.slice(all, new PageParams(1, 25));

        assertThat(middle.items()).hasSize(25).startsWith(25);
        assertThat(middle.totalPages()).isEqualTo(3);
        assertThat(middle.hasPrevious()).isTrue();
        assertThat(middle.hasNext()).isTrue();
        assertThat(PageView.slice(all, new PageParams(2, 25)).items()).hasSize(10);
        assertThat(PageView.slice(all, new PageParams(9, 25)).items()).isEmpty();
    }

    @Test
    void emptyListStillHasOnePage() {
        assertThat(PageView.slice(List.<Integer>of(), new PageParams(0, 25)).totalPages()).isEqualTo(1);
    }
}
