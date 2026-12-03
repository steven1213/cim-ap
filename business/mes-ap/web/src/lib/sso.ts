// MES 的 SSO 接线——实现全在 @cim/shell 的 createSsoBinding。
// 本 ap 不是 IdP，只做 RP：未登录跳 IAM /login?app=MES&redirect=...，
// 登出调 IAM 吊销令牌。dev 通道没有令牌，authStore 会跳过吊销。
import { createSsoBinding } from '@cim/shell';

/** MES 的 SSO 绑定：接入码 MES（与后端 cim.auth.admission.app-code=mes-ap 对齐）。 */
export const sso = createSsoBinding({ app: 'MES' });
