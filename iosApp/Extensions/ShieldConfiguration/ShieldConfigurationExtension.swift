import Foundation
#if canImport(ManagedSettingsUI)
import ManagedSettings
import ManagedSettingsUI
import UIKit

public final class SkillQuestShieldConfigurationDataSource: ShieldConfigurationDataSource {
    public override func configuration(shielding application: Application) -> ShieldConfiguration {
        buildSkillQuestShield(subtitle: "Complete learning quests in Clocky the Finder to earn tokens and unlock play time!")
    }

    public override func configuration(shielding application: Application, in category: ActivityCategory) -> ShieldConfiguration {
        buildSkillQuestShield(subtitle: "This app is protected by Clocky the Finder PlayControl.")
    }

    public override func configuration(shielding webDomain: WebDomain) -> ShieldConfiguration {
        buildSkillQuestShield(subtitle: "This website is restricted by Clocky the Finder PlayControl.")
    }

    private func buildSkillQuestShield(subtitle: String) -> ShieldConfiguration {
        ShieldConfiguration(
            backgroundBlurStyle: .systemUltraThinMaterialDark,
            backgroundColor: UIColor(red: 0.06, green: 0.09, blue: 0.16, alpha: 0.96),
            title: ShieldConfiguration.Label(text: "Time for Clocky the Finder!", color: .white),
            subtitle: ShieldConfiguration.Label(text: subtitle, color: .lightGray),
            primaryButtonLabel: ShieldConfiguration.Label(text: "Back to Clocky the Finder", color: .white),
            primaryButtonBackgroundColor: UIColor(red: 0.15, green: 0.39, blue: 0.92, alpha: 1.0)
        )
    }
}
#endif
