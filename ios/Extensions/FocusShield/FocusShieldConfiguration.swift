import ManagedSettings
import ManagedSettingsUI
import UIKit

final class FocusShieldConfiguration: ShieldConfigurationDataSource {
    override func configuration(shielding application: Application) -> ShieldConfiguration { shield }

    override func configuration(shielding application: Application,
                                in category: ActivityCategory) -> ShieldConfiguration { shield }

    override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration { shield }

    override func configuration(shielding webDomain: WebDomain,
                                in category: ActivityCategory) -> ShieldConfiguration { shield }

    private var shield: ShieldConfiguration {
        ShieldConfiguration(
            backgroundColor: UIColor(red: 8/255, green: 9/255, blue: 12/255, alpha: 1),
            icon: UIImage(systemName: "lock.shield.fill", withConfiguration: UIImage.SymbolConfiguration(pointSize: 44))?
                .withTintColor(.white, renderingMode: .alwaysOriginal),
            title: .init(text: "Focus Zone", color: .white),
            subtitle: .init(text: "This app is paused for your focus session. "
                            + "You can end the session in Focus Zone anytime.", color: .lightGray),
            primaryButtonLabel: .init(text: "Close app", color: .white),
            primaryButtonBackgroundColor: UIColor(red: 0, green: 0.26, blue: 0.85, alpha: 1),
            secondaryButtonLabel: .init(text: "End Focus Zone session", color: .white)
        )
    }
}
