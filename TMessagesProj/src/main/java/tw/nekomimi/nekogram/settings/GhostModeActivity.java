package tw.nekomimi.nekogram.settings;

import org.telegram.messenger.ContactsController;
import org.telegram.ui.PrivacyControlActivity;

/** Existing shortcuts now open Telegram's per-account privacy rules. */
public final class GhostModeActivity extends PrivacyControlActivity {
    public GhostModeActivity() {
        super(ContactsController.PRIVACY_RULES_TYPE_LASTSEEN, true);
    }
}
