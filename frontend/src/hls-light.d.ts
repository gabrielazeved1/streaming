// o export light do hls.js não publica tipos, e a api dele é a mesma do pacote completo
declare module 'hls.js/light' {
  export * from 'hls.js';
  export { default } from 'hls.js';
}
