import Contacts
import ContactsUI
import SenseScanCore
import SwiftUI

/// «Agregar a contactos», as Android's ADD_CONTACT: iOS's own
/// new-contact screen opens filled with what the code had, and nothing is saved until the person
/// saves it there. The note is left out: writing contact notes needs an entitlement Apple grants
/// on request.
enum ResultContact {
    static func draft(_ contact: ScannedContentContact) -> CNMutableContact {
        let draft = CNMutableContact()
        if let name = contact.name?.trimmingCharacters(in: .whitespaces), !name.isEmpty {
            if let parts = PersonNameComponentsFormatter().personNameComponents(from: name),
               parts.givenName != nil || parts.familyName != nil {
                // Titles and suffixes («Dr.», «Jr.») are kept, so no part of the name is lost.
                draft.namePrefix = parts.namePrefix ?? ""
                draft.nameSuffix = parts.nameSuffix ?? ""
                draft.givenName = parts.givenName ?? ""
                draft.middleName = parts.middleName ?? ""
                draft.familyName = parts.familyName ?? ""
            } else {
                draft.givenName = name
            }
        }
        draft.phoneNumbers = contact.phones.map { CNLabeledValue(label: CNLabelPhoneNumberMobile,
                                                                 value: CNPhoneNumber(stringValue: $0)) }
        draft.emailAddresses = contact.emails.map { CNLabeledValue(label: CNLabelHome, value: $0 as NSString) }
        draft.organizationName = contact.organization ?? ""
        draft.jobTitle = contact.title ?? ""
        draft.urlAddresses = contact.urls.map { CNLabeledValue(label: CNLabelURLAddressHomePage, value: $0 as NSString) }
        draft.postalAddresses = contact.addresses.map { line in
            let address = CNMutablePostalAddress()
            address.street = line
            return CNLabeledValue(label: CNLabelHome, value: address)
        }
        return draft
    }
}

/// iOS's new-contact screen in a sheet, closed when the person saves or cancels.
struct NewContactSheet: UIViewControllerRepresentable {
    let contact: CNMutableContact
    let onDone: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onDone: onDone) }

    func makeUIViewController(context: Context) -> UINavigationController {
        let controller = CNContactViewController(forNewContact: contact)
        controller.delegate = context.coordinator
        return UINavigationController(rootViewController: controller)
    }

    func updateUIViewController(_ controller: UINavigationController, context: Context) {}

    final class Coordinator: NSObject, CNContactViewControllerDelegate {
        let onDone: () -> Void
        init(onDone: @escaping () -> Void) { self.onDone = onDone }

        func contactViewController(_ viewController: CNContactViewController, didCompleteWith contact: CNContact?) {
            onDone()
        }
    }
}
