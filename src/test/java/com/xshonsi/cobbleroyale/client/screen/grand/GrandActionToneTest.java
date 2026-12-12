package com.xshonsi.cobbleroyale.client.screen.grand;

import com.xshonsi.cobbleroyale.client.screen.grand.GrandPresentation.ActionTone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GrandActionToneTest {
    @Test
    void actionColorsComeFromProtocolMeaningRatherThanTranslatedText() {
        assertEquals(ActionTone.PRIMARY, GrandPresentationAdapter.toneFor("launch", "2.00"));
        assertEquals(ActionTone.CAUTION, GrandPresentationAdapter.toneFor("all_in", ""));
        assertEquals(ActionTone.DANGER, GrandPresentationAdapter.toneFor("fold", ""));
        assertEquals(ActionTone.POSITIVE, GrandPresentationAdapter.toneFor("cash_out", ""));
        assertEquals(ActionTone.SECONDARY, GrandPresentationAdapter.toneFor("select_zone", "outside:even"));
        assertEquals(ActionTone.NEUTRAL, GrandPresentationAdapter.toneFor("unknown", "fold"));
    }
}
