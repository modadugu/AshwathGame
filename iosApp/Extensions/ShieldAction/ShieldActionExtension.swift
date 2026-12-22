import Foundation
#if canImport(ManagedSettings)
import ManagedSettings

public final class SkillQuestShieldActionDelegate: ShieldActionDelegate {
    public override func handle(
        action: ShieldAction,
        for application: Application,
        completionHandler: @escaping (ShieldActionResponse) -> Void
    ) {
        completionHandler(.close)
    }

    public override func handle(
        action: ShieldAction,
        for webDomain: WebDomain,
        completionHandler: @escaping (ShieldActionResponse) -> Void
    ) {
        completionHandler(.close)
    }
}
#endif
