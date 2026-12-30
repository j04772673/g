# PrintShop — Local Android Storefront

A private, phone-based storefront for showing your 3D prints and collecting order requests. Everything stays on your device.

## What's included

### Storefront
- Modern product cards with rounded corners and shadows
- Large product photos
- Gradient store banner with customizable shop name
- Categories: Fidget Toys, Decorations, Desk Accessories, Other
- Search and sort by price
- Product count badge
- Out-of-stock marking

### Products
- Add / edit / delete products
- Take a photo with the camera or pick from gallery
- Name, price, description, category
- Available colors (comma-separated)
- Stock quantity
- Optional STL model with interactive 3D viewer

### Ordering
- Quantity selector
- Color selection (from product colors or free text)
- Special instructions field
- Live total price
- Attractive Request Order button
- Orders always saved locally first
- Optional email handoff (opens Gmail/email app with filled subject + body; you press Send)

### Orders management
- Tabs: New, Pending, Completed, Cancelled (plus All)
- Customer details, date, quantity, color, notes, total
- Change status from any order card
- Delete orders

### Technical
- Kotlin + Jetpack Compose
- Local storage only (SharedPreferences)
- No server, no subscription, works offline
- GitHub Actions workflow tests and builds the APK

## Email order handoff

Order requests are saved locally before the email app opens. The app uses an Android `ACTION_SEND` intent with `text/plain` for regular email (rather than `message/rfc822`, which can be inconsistently handled by email apps), and fills in the recipient, subject, and full order body. If an STL is attached, it uses an attachment MIME type and grants read access to the file URI.

The customer must still press **Send** in Gmail or their chosen email app. The app does not silently send mail and does not claim that an email was sent.

The order form requires a customer name and includes quantity, available color selection, special instructions, and a calculated total.

## Build the APK with GitHub

1. Create a new empty GitHub repository.
2. Upload the contents of this project (keep the `.github` folder).
3. Open **Actions** → **Build PrintShop APK** → **Run workflow** (or push to `main`).
4. Download the **PrintShop-apk** artifact → extract → install `app-release.apk` on your phone.

## Build locally

Open this folder in Android Studio, let Gradle sync, then **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

## Permissions

- **Camera** — optional, only when you choose "Camera" while adding a product photo.
- Gallery / file access uses the system picker (no broad storage permission required on modern Android).

## App identity

Application ID: `com.example.printshop`. Change it before publishing if you need a unique package name.

## Important behavior

- No payment processing.
- No public website or online marketplace.
- Product and order data live only on the phone.
- Photos and STL files are copied into the app, so moving or deleting the originals is safe.
- Every build is signed with `app/printshop.keystore`. Keep that file: updates only install over a build signed with the same key.
- Back up your device before uninstalling; local data may be removed with the app.
