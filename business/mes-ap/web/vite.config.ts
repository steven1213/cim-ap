import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { createRequire } from 'node:module';
import path from 'node:path';

/**
 * 某个第三方包**实际**的安装目录——兼容「依赖提升到仓库根」与「装在本应用目录」两种布局。
 *
 * <p>不写死 `path.resolve(__dirname, 'node_modules/antd')`：本应用是 npm workspace 成员
 * （根 package.json 的 workspaces 含 `business/* /web`），依赖可能被提升到仓库根，应用目录下
 * 没有 node_modules——拼死路径会得到不存在的路径，报错看着像「没装依赖」，实为路径错。
 * 用 Node 自己的解析，两种布局都能找到真身。</p>
 */
const req = createRequire(import.meta.url);
const dep = (id: string) => path.dirname(req.resolve(`${id}/package.json`));

// MES 业务前端：开发态代理到本省后端（business/mes-ap/server，端口 8083）。
// 后端生产默认 `cim.auth.enabled=true`（经 IAM 统一登录），本地起步为 false（dev 通道）。
export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, 'src'),
      // 平台共享包：源码直引（不经 dist），改组件即热更。
      // 见 docs/platform/web/component-platform-design.md §9。
      '@cim/theme': path.resolve(__dirname, '../../../platform/web/packages/theme/src'),
      '@cim/ui': path.resolve(__dirname, '../../../platform/web/packages/ui/src'),
      '@cim/data': path.resolve(__dirname, '../../../platform/web/packages/data/src'),
      '@cim/shell': path.resolve(__dirname, '../../../platform/web/packages/shell/src'),
      '@cim/i18n': path.resolve(__dirname, '../../../platform/web/packages/i18n/src'),
      '@cim/admin': path.resolve(__dirname, '../../../platform/web/packages/admin/src'),
      // 通知客户端同为源码直引（@cim/shell 的 ShellNotifyBell 依赖它）：
      '@cim/notify-client': path.resolve(__dirname, '../../../platform/web/cim-notify-client/src/index.ts'),
      // @cim/ui 是源码直引，内部 `import 'antd'` 从共享包目录向上查找落不到业务 node_modules，
      // 故显式指向真实安装位置，确保只有一份 antd / React / i18next（否则两份实例 → hook 报错、
      // 切语言只刷新其中一份）。
      antd: dep('antd'),
      dayjs: dep('dayjs'),
      'react-router-dom': dep('react-router-dom'),
      i18next: dep('i18next'),
      'react-i18next': dep('react-i18next'),
      zustand: dep('zustand'),
    },
    // 共享包源码在工程根之外，其 `import 'react'` 从 platform/web 向上解析会落空；
    // dedupe 强制用本应用的副本（也避免两份 React → invalid hook call）。
    dedupe: ['react', 'react-dom'],
  },
  server: {
    port: 5173,
    fs: {
      // dev server 默认只允许读工程根，共享包在根之外，需显式放行。
      allow: ['.', path.resolve(__dirname, '../../../platform/web/cim-notify-client'), path.resolve(__dirname, '../../../platform/web/packages')],
    },
    proxy: {
      '/api': {
        target: 'http://localhost:8083',
        changeOrigin: true,
      },
      // 平台端点（如 /sys/notify/**）另走 /sys 通道；漏配会让 EventSource
      // 打到 vite 自身 → 404 且静默重连。
      '/sys': {
        target: 'http://localhost:8083',
        changeOrigin: true,
      },
    },
  },
  build: {
    rollupOptions: {
      output: {
        // 共享依赖分组：缓存粒度——业务发版只改页面 chunk，vendor 三块命中浏览器缓存。
        manualChunks(id) {
          if (!id.includes('node_modules')) {
            return id.includes('platform/web/packages') ? 'cim-ui' : undefined;
          }
          if (
            id.includes('/react/') ||
            id.includes('/react-dom/') ||
            id.includes('/react-router') ||
            id.includes('/@remix-run/') ||
            id.includes('/scheduler/')
          ) {
            return 'vendor-react';
          }
          if (
            id.includes('/antd/') ||
            id.includes('/@ant-design/') ||
            id.includes('/@rc-component/') ||
            id.includes('/rc-') ||
            id.includes('/dayjs/')
          ) {
            return 'vendor-antd';
          }
          return 'vendor';
        },
      },
    },
  },
});
