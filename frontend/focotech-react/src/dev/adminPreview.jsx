// DEV-ONLY entry: installs sample admin API responses, then boots the normal app.
// Open /admin-preview.html while `npm run dev` is running. `npm run build`
// only builds index.html, so neither this file nor the mocks ship to production.
import { installAdminPreview } from './adminPreviewMocks';

installAdminPreview();
import('../main.jsx');
