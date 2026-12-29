/** The AI companies a person can bring a key from, in the order the api tries them. Free tiers come first. */
export const AI_PROVIDERS = [
  {
    name: 'gemini',
    title: 'Google Gemini',
    header: 'X-Meteor-Gemini-Key',
    free: true,
    blurb: 'A free key from Google AI Studio is enough.',
    console: 'https://aistudio.google.com/apikey',
    consoleLabel: 'Get a key in Google AI Studio',
    prefix: 'AIza…',
  },
  {
    name: 'groq',
    title: 'Groq',
    header: 'X-Meteor-Groq-Key',
    free: true,
    blurb: 'The free tier answers fast.',
    console: 'https://console.groq.com/keys',
    consoleLabel: 'Get a key in the Groq console',
    prefix: 'gsk_…',
  },
  {
    name: 'openrouter',
    title: 'OpenRouter',
    header: 'X-Meteor-OpenRouter-Key',
    free: true,
    blurb: 'One key for many models. Meteor asks for its free ones, so quality varies.',
    console: 'https://openrouter.ai/settings/keys',
    consoleLabel: 'Get a key in OpenRouter',
    prefix: 'sk-or-…',
  },
  {
    name: 'mistral',
    title: 'Mistral',
    header: 'X-Meteor-Mistral-Key',
    free: false,
    blurb: 'Needs API credit or a paid plan.',
    console: 'https://console.mistral.ai/api-keys',
    consoleLabel: 'Get a key in the Mistral console',
    prefix: '',
  },
  {
    name: 'openai',
    title: 'OpenAI',
    header: 'X-Meteor-OpenAI-Key',
    free: false,
    blurb: 'Needs API credit. A ChatGPT plan doesn’t include it.',
    console: 'https://platform.openai.com/api-keys',
    consoleLabel: 'Get a key in the OpenAI platform',
    prefix: 'sk-…',
  },
  {
    name: 'anthropic',
    title: 'Anthropic Claude',
    header: 'X-Meteor-Anthropic-Key',
    free: false,
    blurb: 'Needs API credit. A Claude plan doesn’t include it.',
    console: 'https://platform.claude.com/settings/keys',
    consoleLabel: 'Get a key in the Claude Console',
    prefix: 'sk-ant-…',
  },
  {
    name: 'deepseek',
    title: 'DeepSeek',
    header: 'X-Meteor-DeepSeek-Key',
    free: false,
    blurb: 'Needs API credit.',
    console: 'https://platform.deepseek.com/api_keys',
    consoleLabel: 'Get a key in the DeepSeek platform',
    prefix: 'sk-…',
  },
] as const;

export type AiProvider = (typeof AI_PROVIDERS)[number];
export type AiProviderName = AiProvider['name'];

/** Tells the api which provider to try before the others. It holds no secret. */
export const AI_FIRST_HEADER = 'X-Meteor-AI-First';

/** The request header that carries a provider's key; the api reads it and never stores it. */
export function keyHeader(name: AiProviderName): string {
  return AI_PROVIDERS.find((p) => p.name === name)!.header;
}
