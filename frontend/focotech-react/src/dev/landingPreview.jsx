// DEV-ONLY entry: sample catalog and certificate responses for the public landing page.
// Open /landing-preview.html while `npm run dev` is running.
import { installLandingPreview } from './landingPreviewMocks';

try { localStorage.removeItem('olp_token'); localStorage.removeItem('olp_user'); } catch { /* ignore */ }
if (window.location.hash.startsWith('#dashboard')) window.location.hash = '';
installLandingPreview();
import('../main.jsx');
