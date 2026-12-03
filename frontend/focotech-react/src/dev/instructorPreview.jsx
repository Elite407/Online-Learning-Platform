// DEV-ONLY entry: installs sample instructor API responses, then boots the normal app.
// Open /instructor-preview.html while `npm run dev` is running. `npm run build`
// only builds index.html, so neither this file nor the mocks ship to production.
import { installInstructorPreview } from './instructorPreviewMocks';

installInstructorPreview();
import('../main.jsx');
